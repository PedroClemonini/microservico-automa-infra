"""Bilhetes de uso único que o app-service pede para cada abertura de terminal (válidos por poucos segundos)."""
from __future__ import annotations

import secrets
import time
from dataclasses import dataclass, field

TICKET_SECONDS = 30
MAX_PENDING = 200


@dataclass
class Ticket:
    application_id: int
    host: str
    user: str
    actor_id: int
    actor: str
    created: float = field(default_factory=time.monotonic)


class TicketStore:
    def __init__(self, ttl: float = TICKET_SECONDS):
        self.ttl = ttl
        self._items: dict[str, Ticket] = {}

    def _purge(self):
        now = time.monotonic()
        for key in [k for k, t in self._items.items() if now - t.created > self.ttl]:
            del self._items[key]

    def create(self, ticket: Ticket) -> str:
        self._purge()
        if len(self._items) >= MAX_PENDING:
            raise OverflowError("bilhetes demais pendentes")
        key = secrets.token_urlsafe(32)
        self._items[key] = ticket
        return key

    def consume(self, key: str | None) -> Ticket | None:
        """Devolve e apaga o bilhete (uso único); None se não existe ou venceu."""
        self._purge()
        if not key:
            return None
        return self._items.pop(key, None)
