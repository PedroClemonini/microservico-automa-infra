import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Banner, Button, Input, LinkButton, Select, Table } from '@cloudflare/kumo';
import { InfoIcon, MagnifyingGlassIcon, PlusIcon } from '@phosphor-icons/react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { errorMessage } from '../api/client';
import { resourcesApi, resourceTypesApi } from '../api/endpoints';
import { ConfirmDialog } from '../components/Modal';
import { useToast } from '../components/Toast';
import { EmptyState, ErrorState, PageHeader, Pagination, Spinner, TableCard, ToneBadge } from '../components/ui';
import type { Resource } from '../types';

const PAGE_SIZE = 10;
const ALL = 'all';

export function ResourcesPage() {
  const toast = useToast();
  const queryClient = useQueryClient();
  const [params, setParams] = useSearchParams();
  const name = params.get('q') ?? '';
  const typeId = params.get('type') ? Number(params.get('type')) : undefined;
  const page = Number(params.get('page') ?? 0);

  const [search, setSearch] = useState(name);
  const [deleting, setDeleting] = useState<Resource | null>(null);

  // Busca com pequeno atraso enquanto digita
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

  const types = useQuery({ queryKey: ['resource-types'], queryFn: () => resourceTypesApi.list() });

  // O backend aplica um filtro por vez: o nome tem prioridade sobre o tipo
  const filters = { name: name || undefined, typeId: name ? undefined : typeId, page, size: PAGE_SIZE };
  const query = useQuery({
    queryKey: ['resources', filters],
    queryFn: () => resourcesApi.list(filters),
    placeholderData: keepPreviousData,
  });

  const toggle = useMutation({
    mutationFn: (id: number) => resourcesApi.toggleActive(id),
    onSuccess: (r) => {
      toast.success(r.active ? 'Recurso ativado.' : 'Recurso desativado.');
      void queryClient.invalidateQueries({ queryKey: ['resources'] });
    },
    onError: (err) => toast.error(errorMessage(err)),
  });

  const remove = useMutation({
    mutationFn: (id: number) => resourcesApi.remove(id),
    onSuccess: () => {
      toast.success('Recurso excluído.');
      setDeleting(null);
      void queryClient.invalidateQueries({ queryKey: ['resources'] });
    },
    onError: (err) => {
      toast.error(errorMessage(err));
      setDeleting(null);
    },
  });

  const resources = query.data?.content ?? [];
  const noTypes = types.isSuccess && types.data.content.length === 0;

  const typeItems: Record<string, string> = {
    [ALL]: 'Todos os tipos',
    ...Object.fromEntries((types.data?.content ?? []).map((t) => [String(t.id), t.name])),
  };

  return (
    <>
      <PageHeader
        title="Recursos"
        subtitle="Blocos de comandos reutilizáveis que rodam na VM durante o deploy."
        actions={
          <LinkButton variant="primary" icon={<PlusIcon />} href="/resources/new" disabled={noTypes}>
            Novo recurso
          </LinkButton>
        }
      />

      {noTypes && (
        <Banner
          className="mb-4"
          icon={<InfoIcon weight="fill" />}
          description={
            <>
              Para cadastrar recursos, primeiro{' '}
              <Link className="font-medium underline underline-offset-2" to="/resource-types">crie um tipo de recurso</Link>.
            </>
          }
        />
      )}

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
          aria-label="Filtrar por tipo"
          disabled={!!name}
          value={typeId ? String(typeId) : ALL}
          items={typeItems}
          onValueChange={(v) => setParam('type', v && v !== ALL ? String(v) : undefined)}
        />
      </div>

      <TableCard>
        {query.isPending ? (
          <Spinner />
        ) : query.isError ? (
          <ErrorState message={errorMessage(query.error)} onRetry={() => query.refetch()} />
        ) : resources.length === 0 ? (
          <EmptyState
            title={name || typeId ? 'Nenhum recurso encontrado' : 'Nenhum recurso cadastrado'}
            description={name || typeId ? 'Tente outro filtro.' : 'Recursos agrupam comandos de instalação e configuração para reaproveitar entre aplicações.'}
          />
        ) : (
          <Table>
            <Table.Header>
              <Table.Row>
                <Table.Head>Nome</Table.Head>
                <Table.Head>Tipo</Table.Head>
                <Table.Head>Versão</Table.Head>
                <Table.Head>Conteúdo</Table.Head>
                <Table.Head>Situação</Table.Head>
                <Table.Head aria-label="Ações" />
              </Table.Row>
            </Table.Header>
            <Table.Body>
              {resources.map((r) => (
                <Table.Row key={r.id}>
                  <Table.Cell>
                    <Link className="font-semibold hover:text-kumo-link" to={`/resources/${r.id}`}>{r.name}</Link>
                    {r.description && <div className="max-w-[420px] truncate text-sm text-kumo-subtle">{r.description}</div>}
                  </Table.Cell>
                  <Table.Cell>{r.resourceType?.name ?? '—'}</Table.Cell>
                  <Table.Cell>{r.version || '—'}</Table.Cell>
                  <Table.Cell className="whitespace-nowrap">
                    {r.kind === 'ANSIBLE' ? <ToneBadge tone="info">Ansible</ToneBadge> : `${r.codeSnippet?.length ?? 0} comando(s)`}
                  </Table.Cell>
                  <Table.Cell>{r.active ? <ToneBadge tone="success">Ativo</ToneBadge> : <ToneBadge tone="neutral">Inativo</ToneBadge>}</Table.Cell>
                  <Table.Cell className="text-right whitespace-nowrap">
                    <Button variant="ghost" size="sm" disabled={toggle.isPending} onClick={() => toggle.mutate(r.id)}>
                      {r.active ? 'Desativar' : 'Ativar'}
                    </Button>
                    <Button variant="secondary-destructive" size="sm" className="ml-1" onClick={() => setDeleting(r)}>
                      Excluir
                    </Button>
                  </Table.Cell>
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

      <ConfirmDialog
        open={!!deleting}
        title="Excluir recurso"
        message={<p>Excluir <strong>{deleting?.name}</strong>? Recursos vinculados a aplicações não podem ser excluídos — desative-os ou remova os vínculos antes.</p>}
        confirmLabel="Excluir"
        danger
        busy={remove.isPending}
        onConfirm={() => deleting && remove.mutate(deleting.id)}
        onCancel={() => setDeleting(null)}
      />
    </>
  );
}
