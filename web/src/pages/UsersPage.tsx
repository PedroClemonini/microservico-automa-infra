import { useMemo, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Badge, Button, Input, RefreshButton, Select, Table } from '@cloudflare/kumo';
import { ArrowsClockwiseIcon, ChartBarIcon, CopyIcon, MagnifyingGlassIcon, PencilSimpleIcon, PlusIcon } from '@phosphor-icons/react';
import { ApiError, errorMessage } from '../api/client';
import { adminApi } from '../api/endpoints';
import { Modal } from '../components/Modal';
import { useToast } from '../components/Toast';
import { EmptyState, ErrorState, PageHeader, Spinner, TableCard } from '../components/ui';
import { formatMemory, formatVmSize, ZERO_SIZE } from '../lib/vmSize';
import { useAuth } from '../auth/AuthContext';
import type { UserAccount, UserInput, VmSize } from '../types';

interface Row {
  userId: number;
  name: string | null;
  email: string | null;
  admin: boolean;
  limit: VmSize;
  custom: boolean;
  used: VmSize;
  applications: number;
  /** Conta no auth-service (ausente = só aparece como dono de aplicações) */
  account: UserAccount | null;
}

export function UsersPage() {
  const [search, setSearch] = useState('');
  const [editing, setEditing] = useState<Row | null>(null);
  // null = fechado; 'new' = criar; conta = editar
  const [account, setAccount] = useState<UserAccount | 'new' | null>(null);
  const users = useQuery({ queryKey: ['admin', 'users'], queryFn: adminApi.users });
  const quotas = useQuery({ queryKey: ['admin', 'quotas'], queryFn: adminApi.quotas });

  // Usuários do auth-service + cotas/uso do app-service (quem só aparece nas aplicações também entra)
  const rows = useMemo<Row[]>(() => {
    if (!users.data || !quotas.data) return [];
    const byId = new Map(quotas.data.users.map((q) => [q.userId, q]));
    const list: Row[] = users.data.map((u) => {
      const q = byId.get(u.id);
      byId.delete(u.id);
      return {
        userId: u.id,
        name: u.name,
        email: u.email,
        admin: u.role === 'ADMIN',
        limit: q?.limit ?? quotas.data.defaults,
        custom: q?.custom ?? false,
        used: q?.used ?? ZERO_SIZE,
        applications: q?.applications ?? 0,
        account: u,
      };
    });
    for (const q of byId.values()) {
      list.push({ userId: q.userId, name: q.ownerName, email: q.ownerEmail, admin: false, limit: q.limit, custom: q.custom, used: q.used, applications: q.applications, account: null });
    }
    return list;
  }, [users.data, quotas.data]);

  const term = search.trim().toLowerCase();
  const visible = term ? rows.filter((r) => [r.name, r.email].some((v) => (v ?? '').toLowerCase().includes(term))) : rows;
  const pending = users.isPending || quotas.isPending;
  const error = users.error ?? quotas.error;

  return (
    <>
      <PageHeader
        title="Usuários"
        subtitle={
          quotas.data
            ? `Contas de acesso e cota de recursos de cada usuário (soma das VMs de todas as aplicações dele). Cota padrão: ${formatVmSize(quotas.data.defaults)}.`
            : 'Contas de acesso e cota de recursos de cada usuário (soma das VMs de todas as aplicações dele).'
        }
        actions={
          <>
          <Button variant="primary" icon={<PlusIcon />} onClick={() => setAccount('new')}>
            Novo usuário
          </Button>
          <RefreshButton
            aria-label="Atualizar"
            loading={users.isFetching || quotas.isFetching}
            onClick={() => {
              void users.refetch();
              void quotas.refetch();
            }}
          />
          </>
        }
      />

      <div className="relative mb-4 w-full max-w-xs">
        <MagnifyingGlassIcon className="pointer-events-none absolute top-1/2 left-2.5 -translate-y-1/2 text-kumo-subtle" size={16} />
        <Input
          className="w-full pl-8"
          type="search"
          placeholder="Buscar por nome ou e-mail..."
          aria-label="Buscar usuários"
          passwordManagerIgnore
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
      </div>

      <TableCard>
        {pending ? (
          <Spinner />
        ) : error ? (
          <ErrorState message={errorMessage(error)} onRetry={() => { void users.refetch(); void quotas.refetch(); }} />
        ) : visible.length === 0 ? (
          <EmptyState title={term ? 'Nenhum usuário encontrado' : 'Nenhum usuário'} />
        ) : (
          <div className="overflow-x-auto">
            <Table>
              <Table.Header>
                <Table.Row>
                  <Table.Head>Usuário</Table.Head>
                  <Table.Head>Aplicações</Table.Head>
                  <Table.Head>CPU</Table.Head>
                  <Table.Head>Memória</Table.Head>
                  <Table.Head>Disco</Table.Head>
                  <Table.Head>Cota</Table.Head>
                  <Table.Head />
                </Table.Row>
              </Table.Header>
              <Table.Body>
                {visible.map((r) => (
                  <Table.Row key={r.userId}>
                    <Table.Cell>
                      <div className="font-semibold whitespace-nowrap">
                        {r.name ?? '—'} {r.admin && <Badge variant="info">Admin</Badge>}
                      </div>
                      <div className="text-xs text-kumo-subtle">{r.email ?? `id ${r.userId}`}</div>
                    </Table.Cell>
                    <Table.Cell className="text-sm">{r.applications}</Table.Cell>
                    <UsageCell admin={r.admin} used={r.used.cpuCores} limit={r.limit.cpuCores} format={(n) => `${n}`} unit=" vCPU" />
                    <UsageCell admin={r.admin} used={r.used.memoryMb} limit={r.limit.memoryMb} format={formatMemory} />
                    <UsageCell admin={r.admin} used={r.used.diskGb} limit={r.limit.diskGb} format={(n) => `${n}`} unit=" GB" />
                    <Table.Cell>
                      {r.admin ? (
                        <span className="text-sm whitespace-nowrap text-kumo-subtle">Sem limite</span>
                      ) : r.custom ? (
                        <Badge variant="info">Própria</Badge>
                      ) : (
                        <Badge variant="neutral">Padrão</Badge>
                      )}
                    </Table.Cell>
                    <Table.Cell>
                      <div className="flex justify-end gap-1">
                      {r.account && (
                        <Button size="sm" variant="ghost" icon={<PencilSimpleIcon />} onClick={() => setAccount(r.account)}>
                          Editar
                        </Button>
                      )}
                      {!r.admin && (
                        <Button size="sm" icon={<ChartBarIcon />} onClick={() => setEditing(r)}>
                          Cota
                        </Button>
                      )}
                      </div>
                    </Table.Cell>
                  </Table.Row>
                ))}
              </Table.Body>
            </Table>
          </div>
        )}
      </TableCard>

      {editing && <QuotaDialog row={editing} onClose={() => setEditing(null)} />}
      {account && <UserDialog account={account === 'new' ? null : account} onClose={() => setAccount(null)} />}
    </>
  );
}

function UsageCell({ admin, used, limit, format, unit = '' }: { admin: boolean; used: number; limit: number; format: (n: number) => string; unit?: string }) {
  const over = !admin && used > limit;
  return (
    <Table.Cell className={`text-sm whitespace-nowrap ${over ? 'font-semibold text-kumo-danger' : ''}`} title={over ? 'Acima da cota: deploys bloqueados' : undefined}>
      {format(used)}
      {!admin && <span className={over ? '' : 'text-kumo-subtle'}> / {format(limit)}</span>}
      {unit}
    </Table.Cell>
  );
}

function QuotaDialog({ row, onClose }: { row: Row; onClose: () => void }) {
  const toast = useToast();
  const queryClient = useQueryClient();
  const [cpu, setCpu] = useState(String(row.limit.cpuCores));
  // Memória editada em GB (aceita meio GB), gravada em MB
  const [memoryGb, setMemoryGb] = useState(String(row.limit.memoryMb / 1024));
  const [disk, setDisk] = useState(String(row.limit.diskGb));
  const [errors, setErrors] = useState<Record<string, string>>({});

  const done = (message: string) => {
    void queryClient.invalidateQueries({ queryKey: ['admin', 'quotas'] });
    toast.success(message);
    onClose();
  };
  const onError = (err: unknown) => {
    if (err instanceof ApiError) setErrors(err.fieldErrors);
    toast.error(errorMessage(err));
  };
  const save = useMutation({
    mutationFn: (limit: VmSize) => adminApi.setQuota(row.userId, limit),
    onSuccess: () => done('Cota atualizada.'),
    onError,
  });
  const reset = useMutation({
    mutationFn: () => adminApi.resetQuota(row.userId),
    onSuccess: () => done('Usuário voltou para a cota padrão.'),
    onError,
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    const limit = { cpuCores: Number(cpu), memoryMb: Math.round(Number(memoryGb) * 1024), diskGb: Number(disk) };
    const found: Record<string, string> = {};
    if (!Number.isInteger(limit.cpuCores) || limit.cpuCores < 0) found.cpuCores = 'Use um número inteiro (0 ou mais).';
    if (!Number.isFinite(limit.memoryMb) || limit.memoryMb < 0) found.memoryMb = 'Use um número (0 ou mais).';
    if (!Number.isInteger(limit.diskGb) || limit.diskGb < 0) found.diskGb = 'Use um número inteiro (0 ou mais).';
    setErrors(found);
    if (!Object.keys(found).length) save.mutate(limit);
  }

  const busy = save.isPending || reset.isPending;
  return (
    <Modal
      open
      size="lg"
      title={`Cota de ${row.name ?? row.email ?? `usuário ${row.userId}`}`}
      onClose={() => !busy && onClose()}
      footer={
        <>
          {row.custom && (
            <Button className="mr-auto" variant="ghost" loading={reset.isPending} disabled={busy} onClick={() => reset.mutate()}>
              Usar cota padrão
            </Button>
          )}
          <Button onClick={onClose} disabled={busy}>Cancelar</Button>
          <Button type="submit" form="quota-form" variant="primary" loading={save.isPending} disabled={busy}>
            Salvar
          </Button>
        </>
      }
    >
      <form id="quota-form" className="flex flex-col gap-4" onSubmit={submit}>
        <p className="text-kumo-subtle">
          Hoje as aplicações deste usuário reservam {formatVmSize(row.used)}. Uma cota abaixo disso não apaga nada: o usuário só
          consegue reduzir recursos e os deploys ficam bloqueados até caber.
        </p>
        <div className="grid gap-4 sm:grid-cols-3 [&>*]:min-w-0">
          <Input className="w-full min-w-0" label="CPU (vCPU)" type="number" min={0} step={1} required value={cpu} error={errors.cpuCores} onChange={(e) => setCpu(e.target.value)} />
          <Input className="w-full min-w-0" label="Memória (GB)" type="number" min={0} step={0.5} required value={memoryGb} error={errors.memoryMb} onChange={(e) => setMemoryGb(e.target.value)} />
          <Input className="w-full min-w-0" label="Disco (GB)" type="number" min={0} step={1} required value={disk} error={errors.diskGb} onChange={(e) => setDisk(e.target.value)} />
        </div>
      </form>
    </Modal>
  );
}

const ROLE_ITEMS: Record<UserInput['role'], string> = { USER: 'Usuário', ADMIN: 'Administrador' };
const MIN_PASSWORD = 8;

/** Senha inicial aleatória para o administrador repassar ao usuário */
function generatePassword(length = 16): string {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789';
  const values = crypto.getRandomValues(new Uint32Array(length));
  return Array.from(values, (v) => chars[v % chars.length]).join('');
}

/** Cria (account = null) ou edita uma conta: nome, e-mail, perfil e senha. */
function UserDialog({ account, onClose }: { account: UserAccount | null; onClose: () => void }) {
  const toast = useToast();
  const queryClient = useQueryClient();
  const { session, signIn } = useAuth();
  const self = !!account && account.id === session?.user.id;
  const [name, setName] = useState(account?.name ?? '');
  const [email, setEmail] = useState(account?.email ?? '');
  const [role, setRole] = useState<UserInput['role']>(account?.role ?? 'USER');
  const [password, setPassword] = useState(account ? '' : generatePassword());
  const [errors, setErrors] = useState<Record<string, string>>({});
  // Depois de criar, o diálogo mostra o acesso para o admin copiar (a senha não fica salva em lugar nenhum)
  const [created, setCreated] = useState<{ email: string; password: string } | null>(null);

  const save = useMutation({
    mutationFn: async () => {
      const input = { name: name.trim(), email: email.trim(), role };
      if (!account) return { created: true, token: null, ...(await adminApi.createUser({ ...input, password })) };
      const result = await adminApi.updateUser(account.id, { ...input, password: password || undefined });
      return { created: false, token: result.token };
    },
    onSuccess: (result) => {
      // Própria conta: o token novo leva o e-mail e o nome atualizados
      if (result.token) signIn(result.token);
      void queryClient.invalidateQueries({ queryKey: ['admin', 'users'] });
      void queryClient.invalidateQueries({ queryKey: ['admin', 'quotas'] });
      if (result.created) {
        setCreated({ email: email.trim().toLowerCase(), password });
        return;
      }
      toast.success(password ? 'Usuário atualizado. Repasse a nova senha a ele.' : 'Usuário atualizado.');
      onClose();
    },
    onError: (err) => {
      if (err instanceof ApiError) setErrors(err.fieldErrors);
      toast.error(errorMessage(err));
    },
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    const found: Record<string, string> = {};
    if (!name.trim()) found.name = 'Informe o nome.';
    if (!email.trim()) found.email = 'Informe o e-mail.';
    if ((!account || password) && password.length < MIN_PASSWORD) found.password = `Mínimo de ${MIN_PASSWORD} caracteres.`;
    setErrors(found);
    if (!Object.keys(found).length) save.mutate();
  }

  if (created) {
    const copy = () =>
      navigator.clipboard
        .writeText(`E-mail: ${created.email}\nSenha: ${created.password}`)
        .then(() => toast.success('Acesso copiado.'), () => toast.error('Não foi possível copiar; selecione o texto.'));
    return (
      <Modal
        open
        size="base"
        title="Usuário criado"
        onClose={onClose}
        footer={
          <>
            <Button icon={<CopyIcon />} onClick={copy}>Copiar acesso</Button>
            <Button variant="primary" onClick={onClose}>Concluir</Button>
          </>
        }
      >
        <div className="flex flex-col gap-3">
          <p className="text-kumo-subtle">
            Repasse o acesso ao usuário por um canal seguro. A senha não aparece de novo: se perder, defina outra em Editar.
          </p>
          <div className="rounded-lg border border-kumo-line bg-kumo-tint p-3 font-mono text-sm select-all">
            <div>E-mail: {created.email}</div>
            <div>Senha: {created.password}</div>
          </div>
          <p className="text-sm text-kumo-subtle">Ele pode trocar a senha em Minha conta.</p>
        </div>
      </Modal>
    );
  }

  return (
    <Modal
      open
      size="base"
      title={account ? `Editar ${account.name || account.email}` : 'Novo usuário'}
      onClose={() => !save.isPending && onClose()}
      footer={
        <>
          <Button onClick={onClose} disabled={save.isPending}>Cancelar</Button>
          <Button type="submit" form="user-form" variant="primary" loading={save.isPending}>
            {account ? 'Salvar' : 'Criar usuário'}
          </Button>
        </>
      }
    >
      <form id="user-form" className="flex flex-col gap-4" onSubmit={submit}>
        <Input label="Nome" required autoComplete="off" value={name} error={errors.name} onChange={(e) => setName(e.target.value)} />
        <Input label="E-mail" type="email" required autoComplete="off" value={email} error={errors.email} onChange={(e) => setEmail(e.target.value)} />
        <Select
          className="w-full"
          label="Perfil"
          value={role}
          items={ROLE_ITEMS}
          disabled={self}
          error={errors.role}
          description={self ? 'Você não pode remover o seu próprio acesso de administrador.' : 'Administradores gerenciam recursos, usuários e todas as aplicações.'}
          onValueChange={(v) => v && setRole(v as UserInput['role'])}
        />
        <div className="flex items-end gap-2">
          <Input
            className="w-full font-mono"
            label={account ? 'Nova senha' : 'Senha inicial'}
            type="text"
            autoComplete="new-password"
            passwordManagerIgnore
            spellCheck={false}
            required={!account}
            value={password}
            error={errors.password}
            description={account ? 'Deixe vazio para manter a senha atual.' : 'Repasse ao usuário; ele pode trocá-la em Minha conta.'}
            onChange={(e) => setPassword(e.target.value)}
          />
          <Button type="button" icon={<ArrowsClockwiseIcon />} onClick={() => setPassword(generatePassword())} className="mb-6 shrink-0">
            Gerar
          </Button>
        </div>
      </form>
    </Modal>
  );
}
