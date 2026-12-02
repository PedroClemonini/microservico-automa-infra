"""
Monta o diretório de uma execução: playbook, inventário, arquivos (senha, chaves) e scripts dos recursos.

Nada que veio de fora entra no playbook como texto interpretável: todo valor é gravado com a tag !unsafe
(o Ansible não avalia Jinja nele), e senha, chaves e comandos de script vão em arquivos.
"""
from __future__ import annotations

import ipaddress
import os
from dataclasses import dataclass, field
from pathlib import Path

import yaml

from .validation import HOSTNAME, LINUX_USER, RESERVED_USERS, SSH_KEY, validate_tasks

SERVICE_USER = "automa"
KEYS_FILE = "files/authorized_keys"
PASSWORD_FILE = "files/chpasswd"
REMOTE_PASSWORD_FILE = "/root/.automa-chpasswd"
# CA do terminal no navegador (terminal-service): o sshd aceita os certificados de curta duração que ela assina
USER_CA_FILE = "/etc/ssh/infra-flow-user-ca.pub"
SSHD_DROPIN = "/etc/ssh/sshd_config.d/60-infra-flow-terminal.conf"
# Um arquivo por usuário (%u): o certificado só vale para quem tem arquivo, ou seja, só para o usuário da aplicação.
# Sem isto um certificado com principal "root" entraria como root (PermitRootLogin prohibit-password aceita).
PRINCIPALS_DIR = "/etc/ssh/infra-flow-principals"
MAX_CA_KEYS = 5
MAX_RESOURCES = 100
MAX_COMMANDS = 200


class JobError(ValueError):
    """Pedido de execução inválido (vira 400)."""


@dataclass
class ResourceSpec:
    id: int
    name: str
    kind: str  # SCRIPT | ANSIBLE
    commands: list[str] = field(default_factory=list)
    tasks: list[dict] = field(default_factory=list)


@dataclass
class JobSpec:
    application_id: int
    host: str
    hostname: str
    user: str
    password: str | None
    authorized_keys: list[str]
    resources: list[ResourceSpec]
    timeout_minutes: int
    trusted_user_ca_keys: list[str] = field(default_factory=list)


# --- !unsafe ----------------------------------------------------------------------------------------------------

class Unsafe(str):
    """Texto que o Ansible não deve interpretar (gravado como !unsafe)."""


class _Dumper(yaml.SafeDumper):
    def ignore_aliases(self, data):  # noqa: D401 - nunca gera aliases
        return True


_Dumper.add_representer(Unsafe, lambda d, v: d.represent_scalar("!unsafe", str(v), style='"'))


def unsafe(value):
    """Marca como !unsafe todos os textos (valores, não chaves) de uma estrutura."""
    if isinstance(value, str):
        return Unsafe(value)
    if isinstance(value, list):
        return [unsafe(v) for v in value]
    if isinstance(value, dict):
        return {k: unsafe(v) for k, v in value.items()}
    return value


# --- Validação do pedido ------------------------------------------------------------------------------------------

def _allowed_networks():
    raw = os.environ.get("ALLOWED_TARGET_NETWORKS", "").strip()
    return [ipaddress.ip_network(n.strip()) for n in raw.split(",") if n.strip()]


def parse_job(body: dict) -> JobSpec:
    if not isinstance(body, dict):
        raise JobError("Corpo inválido.")
    try:
        app_id = int(body.get("applicationId"))
    except (TypeError, ValueError):
        raise JobError("applicationId inválido.") from None

    try:
        ip = ipaddress.IPv4Address(str(body.get("host", "")))
    except ValueError:
        raise JobError("host deve ser um IPv4.") from None
    networks = _allowed_networks()
    if networks and not any(ip in n for n in networks):
        raise JobError("host fora das redes permitidas (ALLOWED_TARGET_NETWORKS).")
    if ip.is_loopback or ip.is_unspecified or ip.is_multicast or ip.is_link_local:
        raise JobError("host não permitido.")

    hostname = str(body.get("hostname", ""))
    if not HOSTNAME.match(hostname):
        raise JobError("hostname inválido.")

    user = body.get("user") or {}
    name = str(user.get("name", ""))
    if not LINUX_USER.match(name) or name in RESERVED_USERS:
        raise JobError("usuário SSH inválido.")
    password = user.get("password")
    if password is not None:
        password = str(password)
        if "\n" in password or "\r" in password or ":" in name:
            raise JobError("senha inválida.")
    keys = [str(k).strip() for k in (user.get("authorizedKeys") or []) if str(k).strip()]
    if len(keys) > 20 or not all(SSH_KEY.match(k) for k in keys):
        raise JobError("chaves SSH inválidas.")

    resources = []
    raw_resources = body.get("resources") or []
    if not isinstance(raw_resources, list) or len(raw_resources) > MAX_RESOURCES:
        raise JobError("lista de recursos inválida.")
    for r in raw_resources:
        try:
            rid = int(r.get("id"))
        except (TypeError, ValueError, AttributeError):
            raise JobError("recurso sem id.") from None
        rname = str(r.get("name") or f"#{rid}")[:255]
        kind = str(r.get("kind") or "SCRIPT").upper()
        if kind == "ANSIBLE":
            check = validate_tasks(r.get("tasks") or "")
            if not check.ok:
                raise JobError(f"recurso {rname}: " + "; ".join(check.errors))
            resources.append(ResourceSpec(rid, rname, kind, tasks=check.tasks))
        elif kind == "SCRIPT":
            commands = r.get("commands") or []
            if not isinstance(commands, list) or len(commands) > MAX_COMMANDS:
                raise JobError(f"recurso {rname}: comandos inválidos.")
            resources.append(ResourceSpec(rid, rname, kind, commands=[str(c) for c in commands if c is not None]))
        else:
            raise JobError(f"recurso {rname}: tipo {kind} desconhecido.")

    ca_keys = [str(k).strip() for k in (body.get("trustedUserCaKeys") or []) if str(k).strip()]
    if len(ca_keys) > MAX_CA_KEYS or not all(SSH_KEY.match(k) for k in ca_keys):
        raise JobError("chaves da CA do terminal inválidas.")

    try:
        timeout = int(body.get("timeoutMinutes") or 30)
    except (TypeError, ValueError):
        timeout = 30
    return JobSpec(app_id, str(ip), hostname, name, password, keys, resources, max(1, min(timeout, 120)), ca_keys)


# --- Arquivos da execução -----------------------------------------------------------------------------------------

def step_file(index: int) -> str:
    return f"steps/{index + 1:02d}.sh"


def step_script(commands: list[str]) -> str:
    lines = ["#!/bin/bash", "set -euo pipefail", "export DEBIAN_FRONTEND=noninteractive"]
    for cmd in commands:
        clean = cmd.strip()
        if clean.endswith(","):
            clean = clean[:-1].strip()
        if clean:
            lines.append(clean)
    return "\n".join(lines) + "\n"


ANSIBLE_CFG = """[defaults]
inventory = inventory.ini
host_key_checking = False
retry_files_enabled = False
interpreter_python = auto_silent
timeout = 30
deprecation_warnings = False
callbacks_enabled = automa_events

[ssh_connection]
# VMs são recriadas com o mesmo IP: não guarda host keys
ssh_args = -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null -o ControlMaster=no -o ServerAliveInterval=15
pipelining = True
"""


def write_job(run: Path, spec: JobSpec, key_file: Path) -> None:
    (run / "files").mkdir()
    (run / "steps").mkdir()
    (run / ".tmp").mkdir()
    _write(run / "ansible.cfg", ANSIBLE_CFG)
    _write(run / "inventory.ini",
           f"vm ansible_host={spec.host} ansible_user={SERVICE_USER} ansible_ssh_private_key_file={key_file}\n")
    _write(run / KEYS_FILE, "".join(k + "\n" for k in spec.authorized_keys))
    if spec.password is not None:
        _write(run / PASSWORD_FILE, f"{spec.user}:{spec.password}\n")
    script_index = 0
    for r in spec.resources:
        if r.kind == "SCRIPT":
            _write(run / step_file(script_index), step_script(r.commands))
            script_index += 1
    _write(run / "playbook.yml", generate(spec))


def _write(path: Path, content: str) -> None:
    path.write_text(content, encoding="utf-8")
    path.chmod(0o600)


def generate(spec: JobSpec) -> str:
    user = spec.user
    home = f"/home/{user}"
    tasks: list[dict] = [
        {"name": "Esperar a VM aceitar conexão", "ansible.builtin.wait_for_connection": {"timeout": 300}},
        {"name": "Esperar o cloud-init terminar", "ansible.builtin.command": "cloud-init status --wait",
         "register": "cloudinit", "changed_when": False,
         # 0 = ok, 1 = terminou com erro, 2 = avisos: em todos os casos o cloud-init acabou
         "failed_when": "cloudinit.rc not in [0, 1, 2]"},
        {"name": "Avisar que o cloud-init terminou com erro", "ansible.builtin.debug": {
            "msg": "O cloud-init da criação da VM terminou com erro. Veja /var/log/cloud-init-output.log na VM."},
         "when": "cloudinit.rc == 1"},
        {"name": "Hostname", "ansible.builtin.hostname": unsafe({"name": spec.hostname})},
        {"name": "Hostname em /etc/hosts", "ansible.builtin.lineinfile": unsafe({
            "path": "/etc/hosts", "regexp": r"^127\.0\.1\.1\s", "line": f"127.0.1.1 {spec.hostname}"})},
        {"name": "Impedir o cloud-init de voltar o hostname antigo no reboot", "ansible.builtin.copy": {
            "dest": "/etc/cloud/cloud.cfg.d/99-automa-infra.cfg", "mode": "0644",
            "content": "preserve_hostname: true\nmanage_etc_hosts: false\n"}},
        {"name": unsafe(f"Usuário {user}"), "ansible.builtin.user": unsafe({
            "name": user, "shell": "/bin/bash", "groups": ["sudo"], "append": True, "create_home": True})},
        {"name": unsafe(f"Sudo sem senha para {user}"), "ansible.builtin.copy": unsafe({
            "dest": f"/etc/sudoers.d/90-automa-{user}", "mode": "0440",
            "content": f"{user} ALL=(ALL) NOPASSWD:ALL\n", "validate": "visudo -cf %s"})},
    ]
    if spec.password is not None:
        tasks += [
            {"name": "Enviar senha", "ansible.builtin.copy": {
                "src": PASSWORD_FILE, "dest": REMOTE_PASSWORD_FILE, "mode": "0600"}, "no_log": True},
            {"name": "Definir senha", "ansible.builtin.shell":
                f"chpasswd < {REMOTE_PASSWORD_FILE}; rc=$?; rm -f {REMOTE_PASSWORD_FILE}; exit $rc",
             "no_log": True, "changed_when": True},
        ]
    tasks += [
        {"name": "Pasta .ssh", "ansible.builtin.file": unsafe({
            "path": f"{home}/.ssh", "state": "directory", "owner": user, "group": user, "mode": "0700"})},
        {"name": "Chaves SSH autorizadas", "ansible.builtin.copy": unsafe({
            "src": KEYS_FILE, "dest": f"{home}/.ssh/authorized_keys", "owner": user, "group": user, "mode": "0600"})},
    ]
    if spec.trusted_user_ca_keys:
        # Terminal no navegador: o sshd passa a aceitar certificados da CA do terminal-service. O certificado só vale
        # para o usuário da aplicação (principal) e por poucos minutos; sem a CA, nada muda no acesso por chave.
        tasks += [
            {"name": "CA do terminal no navegador", "ansible.builtin.copy": {
                "dest": USER_CA_FILE, "mode": "0644", "owner": "root", "group": "root",
                "content": unsafe("".join(k + "\n" for k in spec.trusted_user_ca_keys))}, "register": "terminal_ca"},
            {"name": "sshd lê /etc/ssh/sshd_config.d", "ansible.builtin.lineinfile": {
                "path": "/etc/ssh/sshd_config", "line": "Include /etc/ssh/sshd_config.d/*.conf", "insertbefore": "BOF"},
             "register": "terminal_include"},
            {"name": "Pasta dos usuários aceitos pelo terminal", "ansible.builtin.file": {
                "path": PRINCIPALS_DIR, "state": "directory", "mode": "0755", "owner": "root", "group": "root"}},
            {"name": unsafe(f"Terminal só entra como {user}"), "ansible.builtin.copy": unsafe({
                "dest": f"{PRINCIPALS_DIR}/{user}", "content": f"{user}\n", "mode": "0644", "owner": "root", "group": "root"})},
            {"name": "Procurar usuários antigos do terminal", "ansible.builtin.find": unsafe({
                "paths": PRINCIPALS_DIR, "excludes": [user]}), "register": "terminal_stale"},
            {"name": "Remover usuários antigos do terminal", "ansible.builtin.file": {"path": "{{ item.path }}", "state": "absent"},
             "loop": "{{ terminal_stale.files }}", "loop_control": {"label": "{{ item.path }}"}},
            {"name": "sshd confia na CA do terminal", "ansible.builtin.copy": {
                "dest": SSHD_DROPIN, "mode": "0644", "owner": "root", "group": "root",
                "content": "# Infra Flow: terminal no navegador (certificados de curta duração)\n"
                           f"TrustedUserCAKeys {USER_CA_FILE}\n"
                           f"AuthorizedPrincipalsFile {PRINCIPALS_DIR}/%u\n"},
             "register": "terminal_dropin"},
            {"name": "Validar e recarregar o sshd", "ansible.builtin.shell":
                # Com ativação por socket (Ubuntu 24.04) o ssh.service pode estar parado: cada conexão já lê a config
                "sshd -t && if systemctl is-active --quiet ssh; then systemctl reload ssh; fi",
             "when": "terminal_ca.changed or terminal_include.changed or terminal_dropin.changed"},
        ]

    # Cada recurso num bloco: para no primeiro erro dele, o rescue segura a falha e os próximos continuam.
    # O callback automa_events identifica o recurso pela variável automa_resource do bloco.
    script_index = 0
    for r in spec.resources:
        if r.kind == "SCRIPT":
            block = [{"name": "rodar os comandos", "ansible.builtin.script": step_file(script_index)}]
            script_index += 1
        else:
            block = [dict(t) for t in r.tasks]
        # O log não mostra o nome do bloco: cada tarefa leva o nome do recurso na frente
        for i, task in enumerate(block, start=1):
            own = task.get("name") or next((k for k in task if k.startswith("ansible.builtin.")), f"tarefa {i}")
            task["name"] = Unsafe(f"Recurso {r.name}: {own}")
        if r.kind != "SCRIPT":
            block = [{k: (v if k == "name" else unsafe(v)) for k, v in t.items()} for t in block]
        tasks.append({
            "name": Unsafe(f"Recurso: {r.name}"),
            "vars": {"automa_resource": r.id},
            "block": block,
            "rescue": [{"name": "Recurso falhou (os próximos continuam)", "ansible.builtin.meta": "noop"}],
        })

    play = {"name": f"Configurar a VM da aplicação {spec.application_id}", "hosts": "vm", "become": True,
            "gather_facts": False, "tasks": tasks}
    return "---\n" + yaml.dump([play], Dumper=_Dumper, sort_keys=False, allow_unicode=True, width=10_000)
