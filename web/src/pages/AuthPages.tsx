import { useState, type FormEvent, type ReactNode } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { Banner, Button, Input, LayerCard } from '@cloudflare/kumo';
import { InfoIcon, WarningCircleIcon } from '@phosphor-icons/react';
import { ApiError, errorMessage } from '../api/client';
import { authApi } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { BrandLogo } from '../components/Brand';

function AuthCard({ title, subtitle, children, footer }: { title: string; subtitle: string; children: ReactNode; footer: ReactNode }) {
  return (
    <div className="grid min-h-screen place-items-center p-6">
      <LayerCard className="w-full max-w-[400px] p-8">
        <div className="mb-6">
          <BrandLogo className="h-9 w-auto" />
        </div>
        <h1 className="text-xl font-semibold">{title}</h1>
        <p className="mt-1 mb-5 text-kumo-subtle">{subtitle}</p>
        {children}
        <p className="mt-5 text-center text-sm text-kumo-subtle">{footer}</p>
      </LayerCard>
    </div>
  );
}

export function LoginPage() {
  const { signIn, notice } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from ?? '/applications';

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const { token } = await authApi.login(email.trim(), password);
      signIn(token);
      navigate(from, { replace: true });
    } catch (err) {
      setError(err instanceof ApiError && err.status === 401 ? 'E-mail ou senha incorretos.' : errorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <AuthCard
      title="Entrar"
      subtitle="Provisione e acompanhe a infraestrutura das suas aplicações."
      footer="Não tem conta? Peça a um administrador."
    >
      {notice && !error && <Banner className="mb-4" size="sm" icon={<InfoIcon weight="fill" />} description={notice} />}
      {error && <Banner className="mb-4" size="sm" variant="error" icon={<WarningCircleIcon weight="fill" />} description={error} />}
      <form onSubmit={onSubmit} className="flex flex-col gap-4">
        <Input label="E-mail" type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
        <Input label="Senha" type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />
        <Button type="submit" variant="primary" className="w-full" loading={busy}>
          Entrar
        </Button>
      </form>
    </AuthCard>
  );
}
