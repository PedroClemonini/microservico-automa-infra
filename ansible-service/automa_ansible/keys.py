"""
Uma chave SSH por aplicação (ed25519), guardada só neste serviço.

A parte pública vai no cloud-init da VM (usuário de serviço "automa"); a privada nunca sai daqui. Assim, uma
chave vazada dá acesso a uma VM só, e não a todas. A chave é apagada quando a infraestrutura é destruída.
"""
from __future__ import annotations

import os
import shutil
import subprocess
import threading
from pathlib import Path

_lock = threading.Lock()


def keys_dir() -> Path:
    path = Path(os.environ.get("KEYS_DIR", "/var/lib/ansible-service/keys"))
    path.mkdir(parents=True, exist_ok=True)
    path.chmod(0o700)
    return path


def _key_path(app_id: int) -> Path:
    if not isinstance(app_id, int) or app_id <= 0:
        raise ValueError("id de aplicação inválido")
    return keys_dir() / f"app-{app_id}" / "id_ed25519"


def private_key(app_id: int) -> Path | None:
    path = _key_path(app_id)
    return path if path.exists() else None


def public_key(app_id: int) -> str:
    """Devolve a chave pública da aplicação, criando o par na primeira vez."""
    path = _key_path(app_id)
    with _lock:
        if not path.exists():
            path.parent.mkdir(mode=0o700, exist_ok=True)
            tmp = path.with_name("tmp_id_ed25519")
            for p in (tmp, tmp.with_suffix(".pub")):
                p.unlink(missing_ok=True)
            subprocess.run(["ssh-keygen", "-q", "-t", "ed25519", "-N", "", "-C", f"automa-infra-app-{app_id}",
                            "-f", str(tmp)], check=True, capture_output=True, timeout=30)
            tmp.chmod(0o600)
            tmp.with_suffix(".pub").replace(path.with_suffix(".pub"))
            tmp.replace(path)
        return path.with_suffix(".pub").read_text(encoding="utf-8").strip()


def delete(app_id: int) -> bool:
    path = _key_path(app_id)
    with _lock:
        if path.parent.exists():
            shutil.rmtree(path.parent)
            return True
        return False
