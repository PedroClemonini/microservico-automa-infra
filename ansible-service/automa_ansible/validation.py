"""
Validação das tarefas Ansible escritas pelos administradores nos recursos.

O playbook roda no servidor do ansible-service, e o Ansible avalia Jinja ({{ ... }}) e algumas palavras-chave
(when, loop...) NO SERVIDOR. Para que uma tarefa só consiga agir na VM:

- só módulos de uma lista fechada, e só os argumentos listados para cada um (nada que leia ou grave arquivos do
  servidor, como copy src/template/script/fetch);
- só as palavras-chave "name", "become" e o módulo: nada de delegate_to, local_action, when, loop, vars,
  include/import, environment...;
- todo texto vira !unsafe ao gerar o playbook (ver playbook.py), então {{ lookup(...) }} fica literal;
- YAML sem âncoras/aliases (evita "billion laughs") e com tamanho limitado.
"""
from __future__ import annotations

import re
from dataclasses import dataclass, field

import yaml

MAX_TEXT = 64 * 1024
MAX_TASKS = 50
MAX_STRING = 32 * 1024

# Argumentos permitidos por módulo (nomes curtos; aceitamos também ansible.builtin.<nome>).
_COMMON_FILE = {"owner", "group", "mode"}
ALLOWED_MODULES: dict[str, set[str]] = {
    "apt": {"name", "state", "update_cache", "cache_valid_time", "autoremove", "autoclean", "purge",
            "install_recommends", "upgrade", "only_upgrade", "force_apt_get", "deb", "allow_downgrade"},
    "apt_repository": {"repo", "state", "filename", "update_cache", "codename", "mode"},
    "package": {"name", "state", "use"},
    "service": {"name", "state", "enabled"},
    "systemd_service": {"name", "state", "enabled", "daemon_reload", "masked"},
    "systemd": {"name", "state", "enabled", "daemon_reload", "masked"},
    "file": {"path", "state", "recurse", "src", "force", "follow"} | _COMMON_FILE,
    "copy": {"content", "dest", "backup", "force", "src", "remote_src", "directory_mode"} | _COMMON_FILE,
    "lineinfile": {"path", "line", "regexp", "search_string", "state", "insertafter", "insertbefore", "create",
                   "backup", "firstmatch"} | _COMMON_FILE,
    "blockinfile": {"path", "block", "marker", "state", "insertafter", "insertbefore", "create", "backup"} | _COMMON_FILE,
    "replace": {"path", "regexp", "replace", "after", "before", "backup"} | _COMMON_FILE,
    "user": {"name", "state", "shell", "groups", "append", "home", "create_home", "system", "uid", "comment",
             "group", "remove"},
    "group": {"name", "state", "gid", "system"},
    "command": {"cmd", "argv", "chdir", "creates", "removes"},
    "shell": {"cmd", "chdir", "creates", "removes", "executable"},
    "get_url": {"url", "dest", "checksum", "force", "timeout", "url_username", "url_password", "validate_certs",
                "backup"} | _COMMON_FILE,
    "unarchive": {"src", "dest", "remote_src", "creates", "extra_opts", "keep_newer", "exclude", "include"} | _COMMON_FILE,
    "git": {"repo", "dest", "version", "force", "depth", "update", "single_branch", "clone"},
    "pip": {"name", "state", "version", "virtualenv", "virtualenv_command", "requirements", "extra_args"},
    "cron": {"name", "minute", "hour", "day", "month", "weekday", "special_time", "job", "user", "state", "disabled"},
    "wait_for": {"port", "path", "state", "delay", "timeout", "search_regex", "sleep"},
    "hostname": {"name"},
}
# Módulos que aceitam texto livre (ex.: "ansible.builtin.shell: apt-get update")
FREE_FORM = {"command", "shell"}
TASK_KEYWORDS = {"name", "become"}
_SCALARS = (str, int, float, bool)


class _NoAliasLoader(yaml.SafeLoader):
    """SafeLoader que recusa âncoras e aliases."""

    def compose_node(self, parent, index):  # type: ignore[override]
        if self.check_event(yaml.events.AliasEvent):
            event = self.peek_event()
            raise yaml.composer.ComposerError(None, None, "âncoras/aliases (*) não são permitidos", event.start_mark)
        node = super().compose_node(parent, index)
        if getattr(node, "anchor", None):
            raise yaml.composer.ComposerError(None, None, "âncoras (&) não são permitidas", node.start_mark)
        return node


@dataclass
class ValidationResult:
    tasks: list[dict] = field(default_factory=list)
    errors: list[str] = field(default_factory=list)

    @property
    def ok(self) -> bool:
        return not self.errors


def _module_name(key: str) -> str | None:
    short = key[len("ansible.builtin."):] if key.startswith("ansible.builtin.") else key
    return short if short in ALLOWED_MODULES else None


def _check_value(value, where: str, errors: list[str]) -> bool:
    """Só texto, número, booleano, nulo ou lista simples desses (sem mapas aninhados)."""
    items = value if isinstance(value, list) else [value]
    for item in items:
        if not (item is None or isinstance(item, _SCALARS)):
            errors.append(f"{where}: use só textos, números, booleanos ou listas simples")
            return False
        if isinstance(item, str) and len(item) > MAX_STRING:
            errors.append(f"{where}: texto grande demais")
            return False
    return True


def validate_tasks(text: str) -> ValidationResult:
    """Valida o YAML de tarefas e devolve as tarefas normalizadas (módulos com nome completo)."""
    result = ValidationResult()
    errors = result.errors
    if not isinstance(text, str) or not text.strip():
        errors.append("Escreva pelo menos uma tarefa.")
        return result
    if len(text) > MAX_TEXT:
        errors.append(f"YAML grande demais (máximo {MAX_TEXT // 1024} KB).")
        return result
    try:
        data = yaml.load(text, Loader=_NoAliasLoader)  # noqa: S506 (loader seguro, sem aliases)
    except yaml.YAMLError as e:
        mark = getattr(e, "problem_mark", None)
        where = f" (linha {mark.line + 1})" if mark else ""
        problem = getattr(e, "problem", None) or str(e)
        errors.append(f"YAML inválido{where}: {problem}")
        return result

    if isinstance(data, dict):
        data = [data]
    if not isinstance(data, list) or not data:
        errors.append("O YAML deve ser uma lista de tarefas (cada uma começando com \"- name: ...\").")
        return result
    if len(data) > MAX_TASKS:
        errors.append(f"No máximo {MAX_TASKS} tarefas por recurso.")
        return result

    for i, task in enumerate(data, start=1):
        label = f"Tarefa {i}"
        if not isinstance(task, dict):
            errors.append(f"{label}: deve ser um mapa (ex.: \"- name: ...\" com um módulo).")
            continue
        if isinstance(task.get("name"), str) and task["name"].strip():
            label = f"Tarefa {i} ({task['name'].strip()[:60]})"
        modules = []
        normalized: dict = {}
        for key, value in task.items():
            if not isinstance(key, str):
                errors.append(f"{label}: chave inválida.")
                continue
            if key in TASK_KEYWORDS:
                if key == "name" and not isinstance(value, str):
                    errors.append(f"{label}: \"name\" deve ser texto.")
                elif key == "become" and not isinstance(value, bool):
                    errors.append(f"{label}: \"become\" deve ser true ou false.")
                else:
                    normalized[key] = value
                continue
            module = _module_name(key)
            if module is None:
                if key in ("block", "rescue", "always"):
                    errors.append(f"{label}: \"{key}\" não é permitido; escreva as tarefas em sequência.")
                elif "." in key or key.isidentifier():
                    errors.append(f"{label}: \"{key}\" não é permitido. Palavras-chave como when, loop, "
                                  "delegate_to, vars e include não são aceitas, e só alguns módulos são "
                                  "permitidos (veja a lista na tela do recurso).")
                else:
                    errors.append(f"{label}: chave \"{key}\" inválida.")
                continue
            modules.append(module)
            args = _check_args(module, value, label, errors)
            if args is not None:
                normalized["ansible.builtin." + module] = args
        if len(modules) != 1:
            if not modules:
                errors.append(f"{label}: falta o módulo (ex.: ansible.builtin.apt).")
            else:
                errors.append(f"{label}: use um módulo só por tarefa.")
            continue
        result.tasks.append(normalized)

    if errors:
        result.tasks = []
    return result


def _check_args(module: str, value, label: str, errors: list[str]) -> dict | None:
    where = f"{label}, {module}"
    if isinstance(value, str):
        if module not in FREE_FORM:
            errors.append(f"{where}: use argumentos nomeados (ex.: name: nginx).")
            return None
        value = {"cmd": value}
    if not isinstance(value, dict) or not value:
        errors.append(f"{where}: faltam os argumentos do módulo.")
        return None
    allowed = ALLOWED_MODULES[module]
    args: dict = {}
    ok = True
    for arg, v in value.items():
        if not isinstance(arg, str) or arg not in allowed:
            errors.append(f"{where}: argumento \"{arg}\" não é permitido (permitidos: {', '.join(sorted(allowed))}).")
            ok = False
            continue
        if not _check_value(v, f"{where}.{arg}", errors):
            ok = False
            continue
        args[arg] = v
    if not ok:
        return None

    # Regras que impedem ler arquivos do servidor
    if module == "copy":
        if "src" in args and args.get("remote_src") is not True:
            errors.append(f"{where}: \"src\" só com remote_src: true (o arquivo precisa estar na VM); "
                          "para escrever um arquivo use \"content\".")
            return None
        if "content" not in args and "src" not in args:
            errors.append(f"{where}: informe \"content\" (ou src com remote_src: true).")
            return None
    if module == "unarchive" and args.get("remote_src") is not True:
        errors.append(f"{where}: use remote_src: true (o arquivo ou URL é lido pela VM).")
        return None
    if module in ("command", "shell") and not (args.get("cmd") or args.get("argv")):
        errors.append(f"{where}: informe o comando (cmd).")
        return None
    return args


# --- Validação dos dados da execução (vindos do app-service) ---------------------------------------------------

HOSTNAME = re.compile(r"^(?!-)[a-z0-9-]{1,63}(?<!-)$")
LINUX_USER = re.compile(r"^[a-z_][a-z0-9_-]{0,31}$")
SSH_KEY = re.compile(r"^(ssh-(ed25519|rsa|dss)|ecdsa-sha2-nistp(256|384|521)|sk-(ssh-ed25519|ecdsa-sha2-nistp256)@openssh\.com) [A-Za-z0-9+/=]+( [^\r\n]{0,200})?$")
RESERVED_USERS = {"root", "automa"}
