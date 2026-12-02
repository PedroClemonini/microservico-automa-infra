"""
terminal-service: terminal das VMs no navegador.

Fluxo: o app-service confere quem pode abrir (dono da aplicação ou admin) e pede um bilhete de uso único
(POST /tickets, com o token interno). O navegador abre o WebSocket GET /terminal/ws?ticket=... pelo nginx; este serviço
gera um certificado SSH de poucos minutos só para o usuário da aplicação e liga o WebSocket ao shell da VM.

Rotas (só /terminal/ws é exposta pelo gateway; as outras exigem "Authorization: Bearer <TERMINAL_SERVICE_TOKEN>"):
  GET  /health                -> {"ok": true}
  GET  /ca                    -> {"publicKey": "ssh-ed25519 ..."}  (as VMs confiam nela via Ansible)
  POST /tickets {...}         -> {"ticket": "...", "expiresIn": 30}
  GET  /terminal/ws?ticket=&cols=&rows=  WebSocket

Protocolo do WebSocket:
  navegador -> serviço: texto JSON {"type":"input","data":"..."} | {"type":"resize","cols":N,"rows":N}
  serviço -> navegador: binário = saída do terminal; texto JSON {"type":"status"|"error"|"exit", ...}
"""
from __future__ import annotations

import asyncio
import hmac
import ipaddress
import json
import logging
import os
import re
import sys
import time
import uuid
from collections import Counter

import asyncssh
from aiohttp import WSMsgType, web

from .ca import CertificateAuthority
from .tickets import TICKET_SECONDS, Ticket, TicketStore

log = logging.getLogger("terminal-service")
audit = logging.getLogger("terminal-service.audit")

LINUX_USER = re.compile(r"^[a-z_][a-z0-9_-]{0,31}$")
RESERVED_USERS = {"root", "automa"}
IDLE_MINUTES = int(os.environ.get("IDLE_MINUTES", "30"))
MAX_SESSION_HOURS = float(os.environ.get("MAX_SESSION_HOURS", "8"))
MAX_SESSIONS = int(os.environ.get("MAX_SESSIONS", "20"))
MAX_SESSIONS_PER_USER = int(os.environ.get("MAX_SESSIONS_PER_USER", "3"))
MAX_INPUT = 64 * 1024
SSH_PORT = int(os.environ.get("SSH_PORT", "22"))

TOKEN = web.AppKey("token", str)
CA = web.AppKey("ca", CertificateAuthority)
TICKETS = web.AppKey("tickets", TicketStore)
ACTIVE = web.AppKey("active", Counter)


def allowed_networks():
    raw = os.environ.get("ALLOWED_TARGET_NETWORKS", "").strip()
    return [ipaddress.ip_network(n.strip()) for n in raw.split(",") if n.strip()]


def target_allowed(host: str) -> bool:
    try:
        ip = ipaddress.IPv4Address(host)
    except ValueError:
        return False
    if ip.is_loopback or ip.is_unspecified or ip.is_multicast or ip.is_link_local:
        return False
    networks = allowed_networks()
    return not networks or any(ip in n for n in networks)


# --- API interna (app-service) -----------------------------------------------------------------------------------

def _authorized(request: web.Request) -> bool:
    given = request.headers.get("Authorization", "")
    expected = request.app[TOKEN]
    return given.startswith("Bearer ") and hmac.compare_digest(given[7:].encode(), expected.encode())


def _require_auth(request: web.Request):
    if not _authorized(request):
        raise web.HTTPUnauthorized(text=json.dumps({"error": "não autorizado"}), content_type="application/json")


def _bad(message: str):
    return web.HTTPBadRequest(text=json.dumps({"error": message}, ensure_ascii=False), content_type="application/json")


async def health(request: web.Request):
    return web.json_response({"ok": True})


async def ca_public_key(request: web.Request):
    _require_auth(request)
    return web.json_response({"publicKey": request.app[CA].public_key})


async def create_ticket(request: web.Request):
    _require_auth(request)
    try:
        body = await request.json()
    except (json.JSONDecodeError, UnicodeDecodeError):
        raise _bad("JSON inválido.") from None
    if not isinstance(body, dict):
        raise _bad("Corpo inválido.")
    try:
        app_id = int(body.get("applicationId"))
        actor_id = int(body.get("actorId"))
    except (TypeError, ValueError):
        raise _bad("applicationId/actorId inválidos.") from None
    host = str(body.get("host", ""))
    if not target_allowed(host):
        raise _bad("host fora das redes permitidas (ALLOWED_TARGET_NETWORKS).")
    user = str(body.get("user", ""))
    if not LINUX_USER.match(user) or user in RESERVED_USERS:
        raise _bad("usuário SSH inválido.")
    actor = str(body.get("actor") or f"usuário {actor_id}")[:200]
    try:
        key = request.app[TICKETS].create(Ticket(app_id, host, user, actor_id, actor))
    except OverflowError:
        raise web.HTTPServiceUnavailable(text=json.dumps({"error": "muitos terminais sendo abertos"}),
                                         content_type="application/json") from None
    return web.json_response({"ticket": key, "expiresIn": TICKET_SECONDS})


# --- WebSocket -> SSH ----------------------------------------------------------------------------------------------

def _size(request: web.Request, name: str, default: int, top: int) -> int:
    try:
        return max(10, min(int(request.query.get(name, default)), top))
    except ValueError:
        return default


async def terminal(request: web.Request):
    ws = web.WebSocketResponse(heartbeat=30, max_msg_size=MAX_INPUT * 2)
    await ws.prepare(request)

    ticket = request.app[TICKETS].consume(request.query.get("ticket"))
    if ticket is None:
        await _fail(ws, "Acesso ao terminal expirou ou é inválido. Abra o terminal de novo.")
        return ws

    active: Counter = request.app[ACTIVE]
    if sum(active.values()) >= MAX_SESSIONS or active[ticket.actor_id] >= MAX_SESSIONS_PER_USER:
        await _fail(ws, f"Limite de terminais abertos atingido (até {MAX_SESSIONS_PER_USER} por usuário). "
                        "Feche outro terminal e tente de novo.")
        return ws

    session = uuid.uuid4().hex[:12]
    active[ticket.actor_id] += 1
    started = time.monotonic()
    audit.info("abriu sessão=%s app=%s host=%s usuário_vm=%s por=%s (id %s)",
               session, ticket.application_id, ticket.host, ticket.user, ticket.actor, ticket.actor_id)
    reason = "fim"
    try:
        reason = await _bridge(ws, request, ticket, session)
    finally:
        active[ticket.actor_id] -= 1
        if active[ticket.actor_id] <= 0:
            del active[ticket.actor_id]
        audit.info("fechou sessão=%s app=%s duração=%ds motivo=%s",
                   session, ticket.application_id, int(time.monotonic() - started), reason)
    return ws


async def _fail(ws: web.WebSocketResponse, message: str):
    await ws.send_json({"type": "error", "message": message})
    await ws.close(code=4000, message=b"erro")


async def _bridge(ws: web.WebSocketResponse, request: web.Request, ticket: Ticket, session: str) -> str:
    cols = _size(request, "cols", 120, 500)
    rows = _size(request, "rows", 32, 200)
    key, cert = request.app[CA].issue(ticket.user, f"app-{ticket.application_id}-user-{ticket.actor_id}-{session}")

    await ws.send_json({"type": "status", "message": f"Conectando em {ticket.user}@{ticket.host}..."})
    try:
        conn = await asyncio.wait_for(asyncssh.connect(
            ticket.host, port=SSH_PORT, username=ticket.user,
            client_keys=[(key, cert)], agent_path=None, known_hosts=None,  # VMs recriadas reaproveitam o IP
            preferred_auth="publickey", config=None, login_timeout=20,
        ), timeout=25)
    except asyncssh.PermissionDenied:
        await _fail(ws, "A VM recusou o acesso. Ela ainda não confia no terminal: use \"Aplicar configuração\" "
                        "na aplicação e tente de novo.")
        return "acesso negado"
    except (OSError, asyncio.TimeoutError, asyncssh.Error) as e:
        await _fail(ws, f"Não foi possível conectar na VM ({ticket.host}): {e or type(e).__name__}.")
        return "falha de conexão"

    try:
        async with conn:
            process = await conn.create_process(term_type="xterm-256color", term_size=(cols, rows), encoding=None)
            await ws.send_json({"type": "status", "message": "connected"})
            return await _pump(ws, process)
    except asyncssh.Error as e:
        if not ws.closed:
            await _fail(ws, f"A sessão SSH falhou: {e}")
        return "erro ssh"


async def _pump(ws: web.WebSocketResponse, process) -> str:
    last_input = time.monotonic()
    deadline = time.monotonic() + MAX_SESSION_HOURS * 3600

    async def output():
        while True:
            data = await process.stdout.read(32 * 1024)
            if not data:
                return
            await ws.send_bytes(data)

    async def watchdog():
        while True:
            await asyncio.sleep(15)
            now = time.monotonic()
            if now - last_input > IDLE_MINUTES * 60:
                return "inatividade"
            if now > deadline:
                return "tempo máximo"

    async def inputs():
        nonlocal last_input
        async for msg in ws:
            if msg.type != WSMsgType.TEXT:
                continue
            try:
                event = json.loads(msg.data)
            except json.JSONDecodeError:
                continue
            kind = event.get("type")
            if kind == "input":
                data = str(event.get("data", ""))[:MAX_INPUT]
                last_input = time.monotonic()
                process.stdin.write(data.encode("utf-8", "replace"))
            elif kind == "resize":
                try:
                    cols = max(10, min(int(event.get("cols")), 500))
                    rows = max(5, min(int(event.get("rows")), 200))
                except (TypeError, ValueError):
                    continue
                process.change_terminal_size(cols, rows)
        return "navegador fechou"

    tasks = {
        asyncio.create_task(output(), name="output"),
        asyncio.create_task(inputs(), name="inputs"),
        asyncio.create_task(watchdog(), name="watchdog"),
    }
    done, pending = await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
    for task in pending:
        task.cancel()
    finished = done.pop()
    if finished.exception() is not None:
        reason = f"erro: {finished.exception()}"
    elif finished.get_name() == "output":
        reason = "shell encerrado"
    else:
        reason = finished.result() or "fim"

    process.close()
    if not ws.closed:
        if reason in ("inatividade", "tempo máximo"):
            message = ("Sessão encerrada por inatividade." if reason == "inatividade"
                       else "Sessão encerrada: tempo máximo atingido.")
            await ws.send_json({"type": "exit", "message": message})
        else:
            await ws.send_json({"type": "exit", "code": process.exit_status, "message": "Sessão encerrada."})
        await ws.close()
    return reason


def build_app(token: str, ca: CertificateAuthority | None = None) -> web.Application:
    app = web.Application(client_max_size=64 * 1024)
    app[TOKEN] = token
    app[CA] = ca or CertificateAuthority()
    app[TICKETS] = TicketStore()
    app[ACTIVE] = Counter()
    app.router.add_get("/health", health)
    app.router.add_get("/ca", ca_public_key)
    app.router.add_post("/tickets", create_ticket)
    app.router.add_get("/terminal/ws", terminal)
    return app


def main():
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    logging.getLogger("asyncssh").setLevel(logging.WARNING)
    token = os.environ.get("TERMINAL_SERVICE_TOKEN", "")
    if len(token) < 32:
        log.error("Defina TERMINAL_SERVICE_TOKEN com pelo menos 32 caracteres.")
        sys.exit(1)
    host = os.environ.get("LISTEN_HOST", "0.0.0.0")
    port = int(os.environ.get("LISTEN_PORT", "8084"))
    app = build_app(token)
    log.info("terminal-service ouvindo em %s:%d; CA: %s", host, port, app[CA].public_key)
    web.run_app(app, host=host, port=port, print=None, access_log=None)


if __name__ == "__main__":
    main()
