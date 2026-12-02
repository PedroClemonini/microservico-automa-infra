import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from './AuthContext';

export function RequireAuth({ children }: { children: ReactNode }) {
  const { session } = useAuth();
  const location = useLocation();
  if (!session) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  }
  return <>{children}</>;
}

export function GuestOnly({ children }: { children: ReactNode }) {
  const { session } = useAuth();
  if (session) return <Navigate to="/applications" replace />;
  return <>{children}</>;
}

/** Rotas só de administrador (claim role=ADMIN). Usuário comum volta para Aplicações. */
export function RequireAdmin({ children }: { children: ReactNode }) {
  const { session } = useAuth();
  if (!session?.isAdmin) return <Navigate to="/applications" replace />;
  return <>{children}</>;
}
