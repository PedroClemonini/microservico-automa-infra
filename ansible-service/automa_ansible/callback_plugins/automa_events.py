# Callback do ansible-service: grava em AUTOMA_EVENTS_FILE (uma linha JSON por evento) quais recursos
# começaram e quais falharam, com o final da saída do erro. O serviço lê esse arquivo no fim da execução.
from __future__ import annotations

import json
import os
import re

from ansible.plugins.callback import CallbackBase

DOCUMENTATION = """
name: automa_events
type: notification
short_description: resultado por recurso para o ansible-service
description: grava eventos de recurso (variável automa_resource do bloco) em AUTOMA_EVENTS_FILE
"""

MAX_OUTPUT = 3000
# Linhas do cliente SSH que aparecem no stderr e escondem o erro real
SSH_NOISE = re.compile(r"^(debug\d:|OpenSSH_|Transferred: |Bytes per second|channel_req|Authenticated to |"
                       r"(Shared )?[Cc]onnection to .* closed|Warning: Permanently added)")
ANSI = re.compile(r"\x1b\[[0-9;?]*[A-Za-z]")


def _resource_id(task):
    try:
        value = task.get_vars().get("automa_resource")
    except Exception:  # noqa: BLE001
        return None
    try:
        return int(value) if value is not None else None
    except (TypeError, ValueError):
        return None


def failure_output(res: dict) -> str:
    parts = []
    for key in ("stdout", "module_stdout"):
        text = str(res.get(key) or "").replace("\r", "").strip()
        if text:
            parts.append(text)
    for key in ("stderr", "module_stderr"):
        text = "\n".join(l for l in str(res.get(key) or "").replace("\r", "").splitlines()
                         if not SSH_NOISE.search(l.strip())).strip()
        if text:
            parts.append(text)
    msg = str(res.get("msg") or "").strip()
    if msg and msg != "non-zero return code":
        parts.append(msg)
    text = ANSI.sub("", "\n".join(parts)).strip()
    if not text:
        text = f"Falhou com código {res.get('rc', '?')}."
    return text if len(text) <= MAX_OUTPUT else "..." + text[-MAX_OUTPUT:]


class CallbackModule(CallbackBase):
    CALLBACK_VERSION = 2.0
    CALLBACK_TYPE = "notification"
    CALLBACK_NAME = "automa_events"
    CALLBACK_NEEDS_ENABLED = True

    def __init__(self):
        super().__init__()
        self._path = os.environ.get("AUTOMA_EVENTS_FILE")

    def _emit(self, event: dict):
        if not self._path:
            return
        with open(self._path, "a", encoding="utf-8") as f:
            f.write(json.dumps(event, ensure_ascii=False) + "\n")

    def v2_playbook_on_task_start(self, task, is_conditional):
        rid = _resource_id(task)
        if rid is not None:
            self._emit({"event": "start", "resource": rid})

    def _failed(self, result, unreachable=False):
        rid = _resource_id(result._task)
        if rid is None:
            return
        res = dict(result._result or {})
        self._emit({"event": "failed", "resource": rid, "task": result._task.get_name(),
                    "unreachable": unreachable, "output": failure_output(res)})

    def v2_runner_on_failed(self, result, ignore_errors=False):
        if not ignore_errors:
            self._failed(result)

    def v2_runner_on_unreachable(self, result):
        self._failed(result, unreachable=True)
