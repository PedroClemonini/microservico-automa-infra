import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { setUnauthorizedHandler, tokenStorage } from '../api/client';
import { decodeJwt } from '../lib/jwt';

export type Role = 'ADMIN' | 'USER';

export interface Session {
  token: string;
  user: { id: number; name: string; email: string; role: Role };
  /** Atalho para user.role === 'ADMIN' (claim "role" do JWT). */
  isAdmin: boolean;
  expiresAt: number;
}

interface AuthContextValue {
  session: Session | null;
  /** Mensagem a mostrar na tela de login (ex.: sessão expirada). */
  notice: string | null;
  signIn: (token: string) => void;
  signOut: (notice?: string) => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function sessionFromToken(token: string): Session | null {
  const payload = decodeJwt(token);
  if (!payload?.exp || payload.id === undefined || payload.exp * 1000 <= Date.now()) return null;
  const email = payload.sub ?? '';
  // A tela usa o claim só para mostrar/esconder opções; quem autoriza de verdade é o backend
  const role: Role = payload.role === 'ADMIN' ? 'ADMIN' : 'USER';
  return {
    token,
    user: { id: Number(payload.id), name: payload.name || email, email, role },
    isAdmin: role === 'ADMIN',
    expiresAt: payload.exp * 1000,
  };
}

function initialSession(): Session | null {
  const token = tokenStorage.get();
  const session = token ? sessionFromToken(token) : null;
  if (!session) tokenStorage.clear();
  return session;
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [session, setSession] = useState<Session | null>(initialSession);
  const [notice, setNotice] = useState<string | null>(null);

  const signOut = useCallback(
    (message?: string) => {
      tokenStorage.clear();
      setSession(null);
      setNotice(message ?? null);
      queryClient.clear();
    },
    [queryClient],
  );

  const signIn = useCallback((token: string) => {
    const next = sessionFromToken(token);
    if (!next) throw new Error('Token recebido é inválido.');
    tokenStorage.set(token);
    setNotice(null);
    setSession(next);
  }, []);

  // Qualquer 401 da API em requisição autenticada encerra a sessão
  useEffect(() => {
    setUnauthorizedHandler(() => signOut('Sua sessão expirou. Entre novamente.'));
    return () => setUnauthorizedHandler(null);
  }, [signOut]);

  // Encerra a sessão quando o token vence (validade de 24h no backend)
  useEffect(() => {
    if (!session) return;
    const remaining = session.expiresAt - Date.now();
    const timer = window.setTimeout(
      () => signOut('Sua sessão expirou. Entre novamente.'),
      Math.min(Math.max(remaining, 0), 2 ** 31 - 1),
    );
    return () => window.clearTimeout(timer);
  }, [session, signOut]);

  const value = useMemo(() => ({ session, notice, signIn, signOut }), [session, notice, signIn, signOut]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth precisa estar dentro de <AuthProvider>');
  return ctx;
}

/** Use apenas dentro de rotas protegidas. */
export function useSession(): Session {
  const { session } = useAuth();
  if (!session) throw new Error('Sessão ausente');
  return session;
}
