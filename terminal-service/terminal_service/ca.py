"""
Autoridade certificadora SSH do terminal.

As VMs confiam na chave pública desta CA (TrustedUserCAKeys, instalada pelo Ansible). Cada sessão gera um par de
chaves novo, só em memória, e um certificado que vale poucos minutos, só para o usuário da aplicação, sem
encaminhamento de porta/agente/X11. Nenhuma senha ou chave de usuário fica guardada.
"""
from __future__ import annotations

import os
from pathlib import Path

import asyncssh

CERT_MINUTES = int(os.environ.get("CERT_MINUTES", "5"))


class CertificateAuthority:
    def __init__(self, directory: str | os.PathLike | None = None):
        self.dir = Path(directory or os.environ.get("CA_DIR", "/var/lib/terminal-service"))
        self.dir.mkdir(parents=True, exist_ok=True)
        self.dir.chmod(0o700)
        path = self.dir / "user_ca"
        if path.exists():
            self.key = asyncssh.read_private_key(str(path))
        else:
            self.key = asyncssh.generate_private_key("ssh-ed25519", comment="infra-flow-terminal-ca")
            tmp = path.with_suffix(".tmp")
            tmp.write_bytes(self.key.export_private_key("openssh"))
            tmp.chmod(0o600)
            tmp.rename(path)

    @property
    def public_key(self) -> str:
        return self.key.export_public_key("openssh").decode().strip()

    def issue(self, principal: str, key_id: str):
        """Par de chaves novo + certificado de usuário válido por CERT_MINUTES, só para `principal`."""
        user_key = asyncssh.generate_private_key("ssh-ed25519")
        cert = self.key.generate_user_certificate(
            user_key, key_id,
            principals=[principal],
            valid_after="-1m",  # tolera relógio da VM um pouco atrasado
            valid_before=f"+{CERT_MINUTES}m",
            permit_pty=True,
            permit_port_forwarding=False,
            permit_agent_forwarding=False,
            permit_x11_forwarding=False,
            permit_user_rc=False,
        )
        return user_key, cert
