"""
Executa um playbook de forma isolada e transmite o andamento.

Isolamento de cada execução (quando o serviço roda como root no Linux, como no container):
- roda como um usuário só dele (JOB_UIDS, um por vaga), via setpriv com no_new_privs;
- o diretório da execução é 0700 desse usuário e só contém o playbook, os arquivos e a chave DAQUELA VM;
- ambiente limpo: nenhuma variável do serviço (nem o token da API) chega ao ansible-playbook;
- as chaves das outras VMs ficam em KEYS_DIR (0700 do root), fora do alcance da execução.
Fora disso (ex.: desenvolvimento no macOS) roda com o próprio usuário e avisa no log.
"""
from __future__ import annotations

import json
import logging
import os
import shutil
import signal
import subprocess
import sys
import threading
import time
import uuid
from pathlib import Path
from typing import Callable

from . import keys
from .playbook import JobSpec, write_job

log = logging.getLogger("ansible-service.jobs")
CALLBACK_DIR = Path(__file__).resolve().parent / "callback_plugins"


class _Slots:
    def __init__(self):
        raw = os.environ.get("JOB_UIDS", "").strip()
        self.uids = [int(u) for u in raw.split(",") if u.strip()]
        self.isolated = bool(self.uids) and sys.platform.startswith("linux") and os.geteuid() == 0
        size = len(self.uids) if self.isolated else int(os.environ.get("MAX_JOBS", "4"))
        self._free = list(self.uids) if self.isolated else [None] * size
        self._cond = threading.Condition()

    def acquire(self):
        with self._cond:
            while not self._free:
                self._cond.wait()
            return self._free.pop()

    def release(self, slot):
        with self._cond:
            self._free.append(slot)
            self._cond.notify()


_slots: _Slots | None = None


def slots() -> _Slots:
    global _slots
    if _slots is None:
        _slots = _Slots()
        if not _slots.isolated:
            log.warning("Execuções SEM isolamento por usuário (precisa rodar como root no Linux com JOB_UIDS).")
    return _slots


def jobs_dir() -> Path:
    path = Path(os.environ.get("JOBS_DIR", "/var/lib/ansible-service/jobs"))
    path.mkdir(parents=True, exist_ok=True)
    # Outros usuários atravessam (para chegar ao próprio diretório) mas não listam
    path.chmod(0o711)
    return path


def playbook_bin() -> str:
    return os.environ.get("ANSIBLE_PLAYBOOK_BIN") or shutil.which("ansible-playbook") or str(
        Path(sys.executable).with_name("ansible-playbook"))


def run_job(spec: JobSpec, emit: Callable[[dict], None], cancelled: Callable[[], bool]) -> None:
    """Roda a configuração e chama emit() com eventos: log, resource e, por último, done."""
    key = keys.private_key(spec.application_id)
    if key is None:
        emit({"type": "done", "ok": False,
              "error": "Esta aplicação não tem chave de gerenciamento no ansible-service. "
                       "Recrie a infraestrutura para habilitar o gerenciamento."})
        return

    pool = slots()
    slot = pool.acquire()
    run = jobs_dir() / f"app-{spec.application_id}-{uuid.uuid4().hex[:12]}"
    try:
        run.mkdir(mode=0o700)
        job_key = run / "id_ed25519"
        shutil.copyfile(key, job_key)
        job_key.chmod(0o600)
        write_job(run, spec, job_key)
        events_file = run / "events.jsonl"
        events_file.touch(mode=0o600)
        if pool.isolated:
            for path in [run, *run.rglob("*")]:
                os.chown(path, slot, slot, follow_symlinks=False)

        mask = spec.password if spec.password and len(spec.password) >= 4 else None
        def out(line: str):
            emit({"type": "log", "line": line.replace(mask, "******") if mask else line})

        out(f"Ansible: configurando {spec.host} (hostname, usuário, chaves"
            + (f" e {len(spec.resources)} recurso(s) pendente(s)" if spec.resources else "") + ")...")
        if not pool.isolated:
            out("Aviso: execução sem isolamento por usuário (ambiente de desenvolvimento).")

        rc = _execute(run, spec, slot if pool.isolated else None, out, cancelled)
        if rc is None:
            emit({"type": "done", "ok": False, "error": "Execução cancelada ou passou do tempo limite."})
            return

        started, failed = _read_events(events_file)
        for r in spec.resources:
            if r.id in failed:
                emit({"type": "resource", "id": r.id, "ok": False, "output": failed[r.id]})
            elif r.id in started and rc == 0:
                emit({"type": "resource", "id": r.id, "ok": True})
            elif r.id in started:
                emit({"type": "resource", "id": r.id, "ok": False,
                      "output": "A execução parou antes de este recurso terminar."})
        if rc == 0:
            emit({"type": "done", "ok": True})
        else:
            emit({"type": "done", "ok": False, "error": f"ansible-playbook terminou com código {rc}."})
    except Exception as e:  # noqa: BLE001
        log.exception("Falha na execução da aplicação %s", spec.application_id)
        emit({"type": "done", "ok": False, "error": f"Falha interna do ansible-service: {e}"})
    finally:
        shutil.rmtree(run, ignore_errors=True)
        pool.release(slot)


def _execute(run: Path, spec: JobSpec, uid: int | None, out: Callable[[str], None],
             cancelled: Callable[[], bool]) -> int | None:
    binary = playbook_bin()
    bin_dir = str(Path(binary).parent)
    env = {
        "PATH": f"{bin_dir}:/usr/local/bin:/usr/bin:/bin",
        "HOME": str(run),
        "LANG": "C.UTF-8",
        "ANSIBLE_CONFIG": str(run / "ansible.cfg"),
        "ANSIBLE_HOME": str(run / ".ansible"),
        "ANSIBLE_LOCAL_TEMP": str(run / ".tmp"),
        "ANSIBLE_CALLBACK_PLUGINS": str(CALLBACK_DIR),
        "ANSIBLE_NOCOLOR": "1",
        "ANSIBLE_FORCE_COLOR": "0",
        "AUTOMA_EVENTS_FILE": str(run / "events.jsonl"),
        "PYTHONUNBUFFERED": "1",
    }
    command = [binary, "playbook.yml", "-v"]
    if uid is not None:
        command = ["setpriv", f"--reuid={uid}", f"--regid={uid}", "--clear-groups", "--no-new-privs", "--", *command]

    proc = subprocess.Popen(command, cwd=run, env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                            stdin=subprocess.DEVNULL, start_new_session=True, text=True, bufsize=1,
                            errors="replace")
    deadline = time.monotonic() + spec.timeout_minutes * 60
    stopped = threading.Event()

    def watchdog():
        while not stopped.wait(2):
            if cancelled() or time.monotonic() > deadline:
                _kill(proc)
                return
    threading.Thread(target=watchdog, daemon=True).start()
    try:
        assert proc.stdout is not None
        for line in proc.stdout:
            out(line.rstrip("\n"))
        rc = proc.wait()
    finally:
        stopped.set()
    if cancelled() or time.monotonic() > deadline:
        return None
    return rc


def _kill(proc: subprocess.Popen):
    try:
        os.killpg(proc.pid, signal.SIGTERM)
        time.sleep(3)
        os.killpg(proc.pid, signal.SIGKILL)
    except ProcessLookupError:
        pass


def _read_events(path: Path) -> tuple[set[int], dict[int, str]]:
    started: set[int] = set()
    failed: dict[int, str] = {}
    if not path.exists():
        return started, failed
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        try:
            ev = json.loads(line)
            rid = int(ev.get("resource"))
        except (ValueError, TypeError):
            continue
        if ev.get("event") == "start":
            started.add(rid)
        elif ev.get("event") == "failed" and rid not in failed:
            failed[rid] = str(ev.get("output") or "")
    return started, failed
