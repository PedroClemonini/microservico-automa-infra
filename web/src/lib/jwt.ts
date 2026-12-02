export interface JwtPayload {
  sub?: string;
  id?: number;
  name?: string;
  /** Papel emitido pelo auth-service: ADMIN ou USER */
  role?: string;
  exp?: number;
}

/** Lê o payload do JWT (sem validar assinatura — quem valida é o backend). */
export function decodeJwt(token: string): JwtPayload | null {
  const part = token.split('.')[1];
  if (!part) return null;
  try {
    const base64 = part.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(part.length / 4) * 4, '=');
    const bytes = Uint8Array.from(atob(base64), (c) => c.charCodeAt(0));
    return JSON.parse(new TextDecoder().decode(bytes)) as JwtPayload;
  } catch {
    return null;
  }
}
