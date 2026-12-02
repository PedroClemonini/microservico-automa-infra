"""Testes do terminal-service: bilhetes, certificado e o caminho completo WebSocket -> SSH (servidor SSH de teste)."""
import asyncio
import json
import tempfile
import time
import unittest
from unittest import mock

import aiohttp
import asyncssh
from aiohttp.test_utils import TestClient, TestServer

from terminal_service import server as srv
from terminal_service.ca import CertificateAuthority
from terminal_service.tickets import Ticket, TicketStore

TOKEN = "t" * 40
AUTH = {"Authorization": "Bearer " + TOKEN}


class Tickets(unittest.TestCase):
    def test_single_use_and_expiry(self):
        store = TicketStore(ttl=0.2)
        key = store.create(Ticket(1, "10.10.200.5", "dev", 7, "a"))
        self.assertIsNotNone(store.consume(key))
        self.assertIsNone(store.consume(key))  # uso único
        key = store.create(Ticket(1, "10.10.200.5", "dev", 7, "a"))
        time.sleep(0.3)
        self.assertIsNone(store.consume(key))  # venceu
        self.assertIsNone(store.consume(None))


class Certificates(unittest.TestCase):
    def test_certificate_is_short_lived_and_restricted(self):
        with tempfile.TemporaryDirectory() as d:
            ca = CertificateAuthority(d)
            again = CertificateAuthority(d)
            self.assertEqual(ca.public_key, again.public_key)  # CA persiste no diretório
            _, cert = ca.issue("dev", "teste")
            self.assertEqual(list(cert.principals), ["dev"])
            self.assertLessEqual(cert._valid_before - time.time(), 5 * 60 + 5)
            self.assertTrue(cert.options.get("permit-pty"))
            for denied in ("permit-port-forwarding", "permit-agent-forwarding", "permit-X11-forwarding", "permit-user-rc"):
                self.assertFalse(cert.options.get(denied), denied)


class FakeVm:
    """Servidor SSH local que só aceita certificados da CA (como a VM com TrustedUserCAKeys)."""

    def __init__(self, ca_public: str):
        self.ca_public = ca_public
        self.server = None
        self.port = None

    async def start(self):
        ca_line = "cert-authority " + self.ca_public

        class Server(asyncssh.SSHServer):
            def begin_auth(self, username):
                return True

        async def shell(process):
            process.stdout.write(f"ola {process.get_extra_info('username')} {process.term_size[0]}x{process.term_size[1]}\r\n")
            while True:
                try:
                    line = await process.stdin.readline()
                except asyncssh.TerminalSizeChanged:
                    continue
                if not line or line.strip() == "exit":
                    break
                if line.strip() == "size":
                    process.stdout.write(f"{process.term_size[0]}x{process.term_size[1]}\r\n")
                else:
                    process.stdout.write("eco:" + line)
            process.exit(0)

        self.server = await asyncssh.create_server(
            Server, "127.0.0.1", 0,
            server_host_keys=[asyncssh.generate_private_key("ssh-ed25519")],
            authorized_client_keys=asyncssh.import_authorized_keys(ca_line),
            process_factory=shell, encoding="utf-8")
        self.port = self.server.sockets[0].getsockname()[1]

    async def stop(self):
        self.server.close()
        await self.server.wait_closed()


class EndToEnd(unittest.IsolatedAsyncioTestCase):
    async def asyncSetUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.ca = CertificateAuthority(self.tmp.name)
        self.vm = FakeVm(self.ca.public_key)
        await self.vm.start()
        self.patches = [
            mock.patch.object(srv, "SSH_PORT", self.vm.port),
            mock.patch.object(srv, "target_allowed", lambda host: host == "127.0.0.1"),
        ]
        for p in self.patches:
            p.start()
        self.client = TestClient(TestServer(srv.build_app(TOKEN, self.ca)))
        await self.client.start_server()

    async def asyncTearDown(self):
        await self.client.close()
        await self.vm.stop()
        for p in self.patches:
            p.stop()
        self.tmp.cleanup()

    async def ticket(self, user="dev", actor_id=7, host="127.0.0.1"):
        r = await self.client.post("/tickets", headers=AUTH,
                                   json={"applicationId": 3, "host": host, "user": user, "actorId": actor_id, "actor": "a@x"})
        return r.status, await r.json()

    async def read_until(self, ws, needle, timeout=5):
        text = ""
        end = asyncio.get_running_loop().time() + timeout
        while needle not in text:
            msg = await ws.receive(timeout=max(0.1, end - asyncio.get_running_loop().time()))
            if msg.type == aiohttp.WSMsgType.BINARY:
                text += msg.data.decode()
            elif msg.type == aiohttp.WSMsgType.TEXT:
                text += "\n[" + msg.data + "]\n"
            else:
                break
        return text

    async def test_api_requires_token(self):
        self.assertEqual((await self.client.get("/ca")).status, 401)
        self.assertEqual((await self.client.post("/tickets", json={})).status, 401)
        r = await self.client.get("/ca", headers=AUTH)
        self.assertEqual((await r.json())["publicKey"], self.ca.public_key)

    async def test_ticket_validation(self):
        self.assertEqual((await self.ticket(user="root"))[0], 400)
        self.assertEqual((await self.ticket(user="automa"))[0], 400)
        self.assertEqual((await self.ticket(host="10.0.0.1"))[0], 400)

    async def test_full_session(self):
        status, body = await self.ticket()
        self.assertEqual(status, 200)
        ws = await self.client.ws_connect(f"/terminal/ws?ticket={body['ticket']}&cols=100&rows=30")
        text = await self.read_until(ws, "ola dev 100x30")
        self.assertIn('"connected"', text)
        await ws.send_str(json.dumps({"type": "resize", "cols": 90, "rows": 20}))
        await ws.send_str(json.dumps({"type": "input", "data": "size\n"}))
        self.assertIn("90x20", await self.read_until(ws, "90x20"))
        await ws.send_str(json.dumps({"type": "input", "data": "oi\n"}))
        self.assertIn("eco:oi", await self.read_until(ws, "eco:oi"))
        await ws.send_str(json.dumps({"type": "input", "data": "exit\n"}))
        self.assertIn('"exit"', await self.read_until(ws, '"exit"'))
        await ws.close()
        # o bilhete não serve de novo
        ws = await self.client.ws_connect(f"/terminal/ws?ticket={body['ticket']}")
        self.assertIn("expirou", await self.read_until(ws, "expirou"))

    async def test_certificate_only_for_ticket_user(self):
        # bilhete para um usuário cujo certificado não autoriza outro login: o servidor de teste checa o principal
        status, body = await self.ticket(user="dev")
        with mock.patch.object(self.ca, "issue", wraps=lambda principal, key_id: CertificateAuthority.issue(self.ca, "outro", key_id)):
            ws = await self.client.ws_connect(f"/terminal/ws?ticket={body['ticket']}")
            self.assertIn("recusou o acesso", await self.read_until(ws, "recusou"))

    async def test_session_limit_per_user(self):
        sockets = []
        with mock.patch.object(srv, "MAX_SESSIONS_PER_USER", 1):
            _, b1 = await self.ticket()
            ws1 = await self.client.ws_connect(f"/terminal/ws?ticket={b1['ticket']}")
            await self.read_until(ws1, "ola dev")
            sockets.append(ws1)
            _, b2 = await self.ticket()
            ws2 = await self.client.ws_connect(f"/terminal/ws?ticket={b2['ticket']}")
            self.assertIn("Limite", await self.read_until(ws2, "Limite"))
        for ws in sockets:
            await ws.close()


if __name__ == "__main__":
    unittest.main()
