import type { OperatingSystem } from '../types';

export const OPERATING_SYSTEMS: Record<OperatingSystem, { label: string; description: string }> = {
  UBUNTU: { label: 'Ubuntu', description: 'Template 9002' },
  DEBIAN: { label: 'Debian', description: 'Template 9001' },
};

// Mesma regra de SshPublicKeys.java (validação final é no backend)
const SSH_KEY = /^(ssh-ed25519|ssh-rsa|ecdsa-sha2-nistp(256|384|521)|sk-ssh-ed25519@openssh\.com|sk-ecdsa-sha2-nistp256@openssh\.com) [A-Za-z0-9+/]+={0,3}( [^\u0000-\u001f\u007f]{0,200})?$/;
export const MAX_SSH_KEYS = 10;

/** Devolve a mensagem de erro, ou null se todas as linhas forem chaves públicas válidas. */
export function validateSshKeys(text: string): string | null {
  const lines = text.split(/\r?\n/);
  let count = 0;
  for (let i = 0; i < lines.length; i++) {
    const line = lines[i].trim().replace(/\s+/g, ' ');
    if (!line) continue;
    if (line.includes('PRIVATE KEY')) return `A linha ${i + 1} é uma chave PRIVADA. Cole apenas a chave pública (arquivo .pub).`;
    if (!SSH_KEY.test(line)) return `Linha ${i + 1} não é uma chave pública OpenSSH válida (ex.: "ssh-ed25519 AAAA... usuario@maquina").`;
    count++;
  }
  if (count > MAX_SSH_KEYS) return `Informe no máximo ${MAX_SSH_KEYS} chaves.`;
  return null;
}

export function countSshKeys(text: string | null | undefined): number {
  return (text ?? '').split(/\r?\n/).filter((l) => l.trim()).length;
}
