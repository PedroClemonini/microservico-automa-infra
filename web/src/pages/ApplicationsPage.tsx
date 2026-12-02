import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Badge, Input, LinkButton, Select, Table } from '@cloudflare/kumo';
import { MagnifyingGlassIcon, PlusIcon } from '@phosphor-icons/react';
import { errorMessage } from '../api/client';
import { useSession } from '../auth/AuthContext';
import { applicationsApi } from '../api/endpoints';
import { formatDateTime } from '../lib/format';
import { APPLICATION_STATUS, isBusy } from '../lib/status';
import { OPERATING_SYSTEMS } from '../lib/os';
import { EmptyState, ErrorState, PageHeader, Pagination, Spinner, StatusBadge, TableCard } from '../components/ui';

const PAGE_SIZE = 10;
const ALL = 'all';
const STATUS_ITEMS: Record<string, string> = {
  [ALL]: 'Todos os status',
  ...Object.fromEntries(Object.entries(APPLICATION_STATUS).map(([k, v]) => [k, v.label])),
};

export function ApplicationsPage() {
  const { isAdmin } = useSession();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const name = params.get('q') ?? '';
  const status = params.get('status') ?? '';
  const page = Number(params.get('page') ?? 0);
  const [search, setSearch] = useState(name);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      if (search === name) return;
      const next = new URLSearchParams(params);
      if (search) next.set('q', search); else next.delete('q');
      next.delete('page');
      setParams(next, { replace: true });
    }, 300);
    return () => window.clearTimeout(timer);
  }, [search, name, params, setParams]);

  const setParam = (key: string, value: string | undefined) => {
    const next = new URLSearchParams(params);
    if (value) next.set(key, value); else next.delete(key);
    if (key !== 'page') next.delete('page');
    setParams(next);
  };

  const filters = { name: name || undefined, status: status || undefined, page, size: PAGE_SIZE };
  const query = useQuery({
    queryKey: ['applications', filters],
    queryFn: () => applicationsApi.list(filters),
    placeholderData: keepPreviousData,
    // Enquanto houver operação em andamento, atualiza a lista periodicamente
    refetchInterval: (q) => (q.state.data?.content.some((a) => isBusy(a.status)) ? 5000 : false),
  });

  const apps = query.data?.content ?? [];
  const filtered = !!(name || status);

  return (
    <>
      <PageHeader
        title={
          <>
            Aplicações {isAdmin && <Badge variant="info">Administrador</Badge>}
          </>
        }
        subtitle={
          isAdmin
            ? 'Você está como administrador: aparecem as aplicações de todos os usuários.'
            : 'Cada aplicação é uma VM provisionada no Proxmox com os recursos escolhidos.'
        }
        actions={<LinkButton variant="primary" icon={<PlusIcon />} href="/applications/new">Nova aplicação</LinkButton>}
      />

      <div className="mb-4 flex flex-wrap gap-2.5">
        <div className="relative w-full max-w-xs">
          <MagnifyingGlassIcon className="pointer-events-none absolute top-1/2 left-2.5 -translate-y-1/2 text-kumo-subtle" size={16} />
          <Input
            className="w-full pl-8"
            type="search"
            placeholder="Buscar por nome..."
            aria-label="Buscar por nome"
            passwordManagerIgnore
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
        </div>
        <Select
          className="w-52"
          aria-label="Filtrar por status"
          value={status || ALL}
          items={STATUS_ITEMS}
          onValueChange={(v) => setParam('status', v && v !== ALL ? String(v) : undefined)}
        />
      </div>

      <TableCard>
        {query.isPending ? (
          <Spinner />
        ) : query.isError ? (
          <ErrorState message={errorMessage(query.error)} onRetry={() => query.refetch()} />
        ) : apps.length === 0 ? (
          <EmptyState
            title={filtered ? 'Nenhuma aplicação encontrada' : 'Nenhuma aplicação ainda'}
            description={filtered ? 'Tente outro filtro.' : 'Crie uma aplicação, vincule recursos e faça o deploy para subir a VM.'}
            action={!filtered && <LinkButton variant="primary" href="/applications/new">Criar aplicação</LinkButton>}
          />
        ) : (
          <Table>
            <Table.Header>
              <Table.Row>
                <Table.Head>Nome</Table.Head>
                <Table.Head>Status</Table.Head>
                {isAdmin && <Table.Head>Dono</Table.Head>}
                <Table.Head>SO</Table.Head>
                <Table.Head>IP</Table.Head>
                <Table.Head>Último deploy</Table.Head>
                <Table.Head>Criada em</Table.Head>
              </Table.Row>
            </Table.Header>
            <Table.Body>
              {apps.map((app) => (
                <Table.Row key={app.id} className="cursor-pointer hover:bg-kumo-tint" onClick={() => navigate(`/applications/${app.id}`)}>
                  <Table.Cell>
                    <Link className="font-semibold hover:text-kumo-link" to={`/applications/${app.id}`} onClick={(e) => e.stopPropagation()}>
                      {app.name}
                    </Link>
                    {app.description && <div className="max-w-[420px] truncate text-sm text-kumo-subtle">{app.description}</div>}
                  </Table.Cell>
                  <Table.Cell><StatusBadge status={app.status} /></Table.Cell>
                  {isAdmin && (
                    <Table.Cell className="text-sm whitespace-nowrap">{app.createdBy?.name ?? app.createdBy?.email ?? "—"}</Table.Cell>
                  )}
                  <Table.Cell>{OPERATING_SYSTEMS[app.operatingSystem]?.label ?? '—'}</Table.Cell>
                  <Table.Cell className="font-mono text-sm">{app.ipAddress ?? '—'}</Table.Cell>
                  <Table.Cell>{formatDateTime(app.lastDeployedAt)}</Table.Cell>
                  <Table.Cell>{formatDateTime(app.createdAt)}</Table.Cell>
                </Table.Row>
              ))}
            </Table.Body>
          </Table>
        )}
      </TableCard>

      <Pagination
        page={page}
        pageSize={PAGE_SIZE}
        totalElements={query.data?.totalElements ?? 0}
        onChange={(p) => setParam('page', p ? String(p) : undefined)}
      />
    </>
  );
}
