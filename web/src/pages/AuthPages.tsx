import { useState, type ChangeEvent, type FormEvent, type ReactNode } from 'react';
import { Link as RouterLink, useLocation, useNavigate } from 'react-router-dom';
import { Banner, Button, Input, LayerCard } from '@cloudflare/kumo';
import { InfoIcon, WarningCircleIcon } from '@phosphor-icons/react';
import { ApiError, errorMessage } from '../api/client';
import { authApi } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { BrandMark } from '../components/Brand';

function AuthCard({ title, subtitle, children, footer }: { title: string; subtitle: string; children: ReactNode; footer: ReactNode }) {
  return (
    <div className="grid min-h-screen place-items-center p-6">
      <LayerCard className="w-full max-w-[400px] p-8">
        <div className="mb-5 flex items-center gap-2.5 font-semibold">
          <BrandMark />
          <span>Automa Infra</span>
        </div>
        <h1 className="text-xl font-semibold">{title}</h1>
        <p className="mt-1 mb-5 text-kumo-subtle">{subtitle}</p>
        {children}
        <p className="mt-5 text-center text-sm text-kumo-subtle">{footer}</p>
      </LayerCard>
    </div>
  );
}

const linkClass = 'font-medium text-kumo-link hover:underline';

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
      footer={<>Ainda não tem conta? <RouterLink className={linkClass} to="/register">Criar conta</RouterLink></>}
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

export function RegisterPage() {
  const { signIn } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({ name: '', email: '', password: '', confirm: '' });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const set = (key: keyof typeof form) => (e: ChangeEvent<HTMLInputElement>) => setForm({ ...form, [key]: e.target.value });

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    const local: Record<string, string> = {};
    if (form.password.length < 6) local.password = 'A senha deve ter no mínimo 6 caracteres.';
    if (form.password !== form.confirm) local.confirm = 'As senhas não conferem.';
    setFieldErrors(local);
    if (Object.keys(local).length) return;

    setBusy(true);
    setError(null);
    try {
      const { token } = await authApi.register(form.name.trim(), form.email.trim(), form.password);
      signIn(token);
      navigate('/applications', { replace: true });
    } catch (err) {
      if (err instanceof ApiError) setFieldErrors(err.fieldErrors);
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <AuthCard
      title="Criar conta"
      subtitle="Leva menos de um minuto."
      footer={<>Já tem conta? <RouterLink className={linkClass} to="/login">Entrar</RouterLink></>}
    >
      {error && <Banner className="mb-4" size="sm" variant="error" icon={<WarningCircleIcon weight="fill" />} description={error} />}
      <form onSubmit={onSubmit} className="flex flex-col gap-4">
        <Input label="Nome" autoComplete="name" required value={form.name} error={fieldErrors.name} onChange={set('name')} />
        <Input label="E-mail" type="email" autoComplete="email" required value={form.email} error={fieldErrors.email} onChange={set('email')} />
        <Input
          label="Senha"
          type="password"
          autoComplete="new-password"
          required
          value={form.password}
          error={fieldErrors.password}
          description="Mínimo de 6 caracteres."
          onChange={set('password')}
        />
        <Input
          label="Confirmar senha"
          type="password"
          autoComplete="new-password"
          required
          value={form.confirm}
          error={fieldErrors.confirm}
          onChange={set('confirm')}
        />
        <Button type="submit" variant="primary" className="w-full" loading={busy}>
          Criar conta
        </Button>
      </form>
    </AuthCard>
  );
}
