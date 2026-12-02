import unittest

from automa_ansible.playbook import JobError, generate, parse_job
from automa_ansible.validation import validate_tasks

GOOD = """
- name: Instalar nginx
  ansible.builtin.apt:
    name: nginx
    state: present
    update_cache: true
- name: Ligar
  service: {name: nginx, state: started, enabled: true}
- name: Comando livre
  ansible.builtin.shell: echo "{{ lookup('env', 'HOME') }}" > /tmp/x
"""


class ValidateTasks(unittest.TestCase):
    def test_good(self):
        r = validate_tasks(GOOD)
        self.assertTrue(r.ok, r.errors)
        self.assertEqual(len(r.tasks), 3)
        self.assertIn("ansible.builtin.service", r.tasks[1])
        self.assertEqual(r.tasks[2]["ansible.builtin.shell"], {"cmd": "echo \"{{ lookup('env', 'HOME') }}\" > /tmp/x"})

    def assertRejected(self, text, fragment):
        r = validate_tasks(text)
        self.assertFalse(r.ok, f"deveria recusar: {text}")
        self.assertTrue(any(fragment in e for e in r.errors), r.errors)

    def test_rejects_controller_access(self):
        self.assertRejected("- name: x\n  ansible.builtin.apt: {name: a}\n  delegate_to: localhost\n", "delegate_to")
        self.assertRejected("- local_action: {module: shell, cmd: id}\n", "local_action")
        self.assertRejected("- name: x\n  ansible.builtin.debug: {msg: oi}\n", "debug")
        self.assertRejected("- ansible.builtin.template: {src: /etc/passwd, dest: /tmp/p}\n", "template")
        self.assertRejected("- ansible.builtin.copy: {src: /etc/passwd, dest: /tmp/p}\n", "remote_src")
        self.assertRejected("- ansible.builtin.fetch: {src: /etc/passwd, dest: /tmp}\n", "fetch")
        self.assertRejected("- ansible.builtin.script: /etc/passwd\n", "script")
        self.assertRejected("- ansible.builtin.unarchive: {src: /etc/x.tgz, dest: /tmp}\n", "remote_src")
        self.assertRejected("- ansible.builtin.include_tasks: x.yml\n", "include_tasks")
        self.assertRejected("- ansible.builtin.set_fact: {a: b}\n", "set_fact")

    def test_rejects_expression_keywords(self):
        for kw in ("when: true", "loop: [1]", "vars: {a: 1}", "environment: {A: b}", "register: r",
                   "notify: x", "become_user: root", "connection: local", "args: {cmd: id}"):
            self.assertRejected(f"- name: x\n  ansible.builtin.apt: {{name: a}}\n  {kw}\n", kw.split(":")[0])

    def test_rejects_bad_args_and_shapes(self):
        self.assertRejected("- ansible.builtin.apt: {name: a, foo: b}\n", "foo")
        self.assertRejected("- ansible.builtin.apt: nginx\n", "argumentos nomeados")
        self.assertRejected("- ansible.builtin.apt: {name: {a: b}}\n", "listas simples")
        self.assertRejected("- name: x\n", "falta o módulo")
        self.assertRejected("- ansible.builtin.apt: {name: a}\n  ansible.builtin.service: {name: a}\n", "um módulo só")
        self.assertRejected("- block:\n  - ansible.builtin.apt: {name: a}\n", "block")
        self.assertRejected("a: &x [1]\nb: *x\n", "aliases")
        self.assertRejected("- [unclosed\n", "YAML inválido")
        self.assertRejected("", "pelo menos uma")
        self.assertRejected("- ansible.builtin.command: {chdir: /tmp}\n", "cmd")


class PlaybookIsUnsafe(unittest.TestCase):
    def test_all_user_text_is_unsafe(self):
        spec = parse_job({
            "applicationId": 1, "host": "10.10.200.5", "hostname": "h1",
            "user": {"name": "dev", "password": "p", "authorizedKeys": []},
            "resources": [{"id": 7, "name": "{{ lookup('env','X') }}", "kind": "ANSIBLE", "tasks": GOOD},
                          {"id": 8, "name": "s", "kind": "SCRIPT", "commands": ["echo {{ x }}"]}],
        })
        text = generate(spec)
        # todo texto com {{ do usuário está marcado como !unsafe
        for line in text.splitlines():
            if "lookup" in line:
                self.assertIn("!unsafe", line, line)
        self.assertNotIn("echo {{ x }}", text)  # comandos de script vão em arquivo

    def test_parse_job_rejections(self):
        base = {"applicationId": 1, "host": "10.10.200.5", "hostname": "h1", "user": {"name": "dev"}}
        for change, msg in [({"host": "127.0.0.1"}, "host"), ({"host": "x"}, "IPv4"), ({"hostname": "a_b"}, "hostname"),
                            ({"user": {"name": "root"}}, "usuário"), ({"user": {"name": "automa"}}, "usuário"),
                            ({"user": {"name": "dev", "authorizedKeys": ["lixo"]}}, "chaves"),
                            ({"resources": [{"id": 1, "kind": "ANSIBLE", "tasks": "- ansible.builtin.debug: {msg: x}"}]}, "debug")]:
            with self.assertRaises(JobError) as ctx:
                parse_job({**base, **change})
            self.assertIn(msg, str(ctx.exception))


class TerminalCa(unittest.TestCase):
    CA = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIOMqqnkVzrm0SdG6UOoqKLsabgH5C9okWi0dh2l9GKJl infra-flow-terminal-ca"

    def job(self, **extra):
        return {"applicationId": 1, "host": "10.10.200.5", "hostname": "h1", "user": {"name": "dev"}, **extra}

    def test_ca_installed_when_sent(self):
        text = generate(parse_job(self.job(trustedUserCaKeys=[self.CA])))
        self.assertIn("TrustedUserCAKeys /etc/ssh/infra-flow-user-ca.pub", text)
        self.assertIn("!unsafe", text.split("CA do terminal no navegador")[1].split("name:")[0])
        self.assertIn("sshd -t", text)
        self.assertIn("AuthorizedPrincipalsFile /etc/ssh/infra-flow-principals/%u", text)
        self.assertIn('dest: !unsafe "/etc/ssh/infra-flow-principals/dev"', text)

    def test_without_ca_nothing_changes(self):
        self.assertNotIn("TrustedUserCAKeys", generate(parse_job(self.job())))

    def test_invalid_ca_rejected(self):
        for bad in (["lixo"], [self.CA + "\nAuthorizedKeysFile /tmp/x"], [self.CA] * 6):
            with self.assertRaises(JobError):
                parse_job(self.job(trustedUserCaKeys=bad))


if __name__ == "__main__":
    unittest.main()
