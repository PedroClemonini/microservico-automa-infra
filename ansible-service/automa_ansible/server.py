"""
API HTTP interna do ansible-service (só na rede interna, nunca exposta pelo gateway).

Todas as rotas, menos /health, exigem "Authorization: Bearer <ANSIBLE_SERVICE_TOKEN>".

  GET    /health                     -> {"ok": true}
  POST   /keys/{applicationId}       -> {"publicKey": "..."}   (cria o par na primeira vez)
  DELETE /keys/{applicationId}       -> 204                    (VM destruída)
  POST   /validate {"tasks": "yaml"} -> {"ok": bool, "errors": [...], "taskCount": n}
  POST   /jobs {...}                 -> application/x-ndjson, um evento por linha:
         {"type":"log","line":...} | {"type":"resource","id":..,"ok":..,"output":..} | {"type":"done","ok":..,"error":..}
"""
from __future__ import annotations

import hmac
import json
import logging
import os
import re
import sys
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from . import keys
from .jobs import run_job, slots
from .playbook import JobError, parse_job
from .validation import validate_tasks

log = logging.getLogger("ansible-service")
MAX_BODY = 2 * 1024 * 1024
KEY_PATH = re.compile(r"^/keys/(\d{1,12})$")


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version = "ansible-service"
    sys_version = ""

    # --- utilitários -------------------------------------------------------------------------------------------
    def log_message(self, fmt, *args):  # noqa: D401
        log.info("%s %s", self.address_string(), fmt % args)

    def _json(self, status: int, body: dict | None = None):
        data = b"" if body is None else json.dumps(body, ensure_ascii=False).encode()
        self.send_response(status)
        if body is not None:
            self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def _authorized(self) -> bool:
        expected = self.server.token  # type: ignore[attr-defined]
        given = self.headers.get("Authorization", "")
        if given.startswith("Bearer ") and hmac.compare_digest(given[7:].encode(), expected.encode()):
            return True
        self._json(401, {"error": "não autorizado"})
        return False

    def _body(self) -> dict | None:
        try:
            length = int(self.headers.get("Content-Length", "0"))
        except ValueError:
            length = -1
        if length < 0 or length > MAX_BODY:
            self._json(413, {"error": "corpo grande demais"})
            return None
        try:
            return json.loads(self.rfile.read(length) or b"{}")
        except json.JSONDecodeError:
            self._json(400, {"error": "JSON inválido"})
            return None

    # --- rotas -------------------------------------------------------------------------------------------------
    def do_GET(self):
        if self.path == "/health":
            self._json(200, {"ok": True, "isolated": slots().isolated})
        else:
            self._json(404, {"error": "não encontrado"})

    def do_DELETE(self):
        if not self._authorized():
            return
        m = KEY_PATH.match(self.path)
        if not m:
            return self._json(404, {"error": "não encontrado"})
        keys.delete(int(m.group(1)))
        self._json(204)

    def do_POST(self):
        if not self._authorized():
            return
        m = KEY_PATH.match(self.path)
        if m:
            self._body()  # descarta
            return self._json(200, {"publicKey": keys.public_key(int(m.group(1)))})
        if self.path == "/validate":
            body = self._body()
            if body is None:
                return
            result = validate_tasks(body.get("tasks") if isinstance(body, dict) else None)
            return self._json(200, {"ok": result.ok, "errors": result.errors, "taskCount": len(result.tasks)})
        if self.path == "/jobs":
            body = self._body()
            if body is None:
                return
            try:
                spec = parse_job(body)
            except JobError as e:
                return self._json(400, {"error": str(e)})
            return self._stream_job(spec)
        self._json(404, {"error": "não encontrado"})

    def _stream_job(self, spec):
        self.send_response(200)
        self.send_header("Content-Type", "application/x-ndjson; charset=utf-8")
        self.send_header("Transfer-Encoding", "chunked")
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        broken = threading.Event()
        lock = threading.Lock()

        def emit(event: dict):
            if broken.is_set():
                return
            data = (json.dumps(event, ensure_ascii=False) + "\n").encode()
            try:
                with lock:
                    self.wfile.write(b"%x\r\n%s\r\n" % (len(data), data))
                    self.wfile.flush()
            except OSError:
                # app-service desconectou: cancela a execução
                broken.set()

        log.info("Execução da aplicação %s em %s (%d recurso(s))", spec.application_id, spec.host, len(spec.resources))
        run_job(spec, emit, broken.is_set)
        if not broken.is_set():
            try:
                self.wfile.write(b"0\r\n\r\n")
                self.wfile.flush()
            except OSError:
                pass
        self.close_connection = True


def main():
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    token = os.environ.get("ANSIBLE_SERVICE_TOKEN", "")
    if len(token) < 32:
        log.error("Defina ANSIBLE_SERVICE_TOKEN com pelo menos 32 caracteres.")
        sys.exit(1)
    host = os.environ.get("LISTEN_HOST", "0.0.0.0")
    port = int(os.environ.get("LISTEN_PORT", "8083"))
    keys.keys_dir()
    server = ThreadingHTTPServer((host, port), Handler)
    server.daemon_threads = True
    server.token = token  # type: ignore[attr-defined]
    log.info("ansible-service ouvindo em %s:%d (isolamento por usuário: %s)", host, port,
             "sim" if slots().isolated else "NÃO")
    server.serve_forever()


if __name__ == "__main__":
    main()
