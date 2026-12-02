import { useState } from 'react';
import { useSession } from '../../auth/AuthContext';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Button, LinkButton, Select } from '@cloudflare/kumo';
import { CaretDownIcon, CaretRightIcon, LinkSimpleIcon, PlusIcon } from '@phosphor-icons/react';
import { errorMessage } from '../../api/client';
import { applicationResourcesApi, resourcesApi, resourceTypesApi } from '../../api/endpoints';
import { ConfirmDialog } from '../../components/Modal';
import { useToast } from '../../components/Toast';
import { Card, EmptyState, ErrorState, Spinner, ToneBadge } from '../../components/ui';
import { formatDateTime } from '../../lib/format';
import { mayHaveInfrastructure } from '../../lib/status';
import type { Application, ApplicationResourceLink } from '../../types';

export function ResourcesTab({ app }: { app: Application }) {
  const toast = useToast();
  const queryClient = useQueryClient();
  const [selected, setSelected] = useState<string | null>(null);
  const [unlinking, setUnlinking] = useState<ApplicationResourceLink | null>(null);
  const [expanded, setExpanded] = useState<number | null>(null);

  const links = useQuery({
    queryKey: ['links', app.id],
    queryFn: () => applicationResourcesApi.listByApplication(app.id),
  });
  const available = useQuery({
    queryKey: ['resources', { active: true, page: 0, size: 200 }],
    queryFn: () => resourcesApi.list({ active: true, page: 0, size: 200 }),
  });

  // Sem tipo de recurso não dá para cadastrar recurso (mesma regra da tela Recursos)
  const { isAdmin } = useSession();
  const types = useQuery({ queryKey: ['resource-types'], queryFn: () => resourceTypesApi.list(), enabled: isAdmin });
  const noTypes = types.isSuccess && types.data.content.length === 0;

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['links', app.id] });

  const link = useMutation({
    mutationFn: (resourceId: number) => applicationResourcesApi.link(app.id, resourceId),
    onSuccess: () => {
      setSelected(null);
      toast.success(
        app.managementEnabled
          ? 'Recurso vinculado. Use "Aplicar configuração" para instalar na VM.'
          : app.vmId != null && mayHaveInfrastructure(app.status)
            ? 'Recurso vinculado. Esta VM foi criada antes do Ansible: recrie a infraestrutura para instalar.'
            : 'Recurso vinculado. Ele será instalado no próximo deploy.',
      );
      void invalidate();
    },
    onError: (err) => toast.error(errorMessage(err)),
  });

  const unlink = useMutation({
    mutationFn: (linkId: number) => applicationResourcesApi.unlink(linkId),
    onSuccess: () => {
      setUnlinking(null);
      toast.success('Vínculo removido.');
      void invalidate();
    },
    onError: (err) => {
      setUnlinking(null);
      toast.error(errorMessage(err));
    },
  });

  if (links.isPending) return <Spinner />;
  if (links.isError) return <ErrorState message={errorMessage(links.error)} onRetry={() => links.refetch()} />;

  const linked = links.data.content;
  const linkedIds = new Set(linked.map((l) => l.resources.id));
  const options = (available.data?.content ?? []).filter((r) => !linkedIds.has(r.id));
  const items = Object.fromEntries(
    options.map((r) => [String(r.id), `${r.name}${r.version ? ` ${r.version}` : ''} — ${r.resourceType?.name ?? 'sem tipo'}`]),
  );

  return (
    <div className="flex flex-col gap-4">
      <Card title="Adicionar recurso">
        <p className="mb-3 text-kumo-subtle">
          O Ansible roda os comandos na VM na ordem abaixo durante o deploy. Recursos novos, editados ou que falharam ficam
          pendentes até você clicar em <strong>Aplicar configuração</strong> ou reimplantar. Um recurso com falha não impede os
          outros. Só recursos ativos podem ser vinculados.
        </p>
        <div className="flex flex-wrap gap-2.5">
          <Select
            className="w-full max-w-md"
            aria-label="Recurso para vincular"
            placeholder={options.length ? 'Selecione um recurso...' : 'Nenhum recurso disponível'}
            disabled={!options.length}
            loading={available.isPending}
            value={selected}
            items={items}
            onValueChange={(v) => setSelected(v ? String(v) : null)}
          />
          <Button
            variant="primary"
            icon={<LinkSimpleIcon />}
            disabled={!selected}
            loading={link.isPending}
            onClick={() => selected && link.mutate(Number(selected))}
          >
            Vincular
          </Button>
          {isAdmin && (
            <LinkButton variant="ghost" icon={<PlusIcon />} href="/resources/new" disabled={noTypes || types.isPending}>
              Criar recurso
            </LinkButton>
          )}
        </div>
        {isAdmin && noTypes && (
          <p className="mt-2 text-sm text-kumo-subtle">
            Para criar recursos, primeiro{' '}
            <Link className="font-medium text-kumo-link hover:underline" to="/resource-types">crie um tipo de recurso</Link>.
          </p>
        )}
        {!isAdmin && available.isSuccess && options.length === 0 && (
          <p className="mt-2 text-sm text-kumo-subtle">
            Não há recursos disponíveis. Recursos são cadastrados por um administrador.
          </p>
        )}
      </Card>

      <Card title={`Recursos vinculados (${linked.length})`}>
        {linked.length === 0 ? (
          <EmptyState title="Nenhum recurso vinculado" description="Sem recursos, a VM sobe só com o sistema base e o usuário SSH." />
        ) : (
          <ol className="divide-y divide-kumo-line">
            {linked.map((l, index) => (
              <li key={l.id} className="py-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-3">
                    <span className="inline-grid size-7 shrink-0 place-items-center rounded-full bg-kumo-tint text-xs font-bold text-kumo-link">
                      {index + 1}
                    </span>
                    <div>
                      <div className="flex flex-wrap items-center gap-2 font-semibold">
                        {l.resources.name} {l.resources.version && <span className="font-normal text-kumo-subtle">{l.resources.version}</span>}
                        {app.vmId != null &&
                          (l.appliedAt ? (
                            <ToneBadge tone="success">Aplicado</ToneBadge>
                          ) : l.lastError ? (
                            <ToneBadge tone="danger">Falhou</ToneBadge>
                          ) : (
                            <ToneBadge tone="warning">Pendente</ToneBadge>
                          ))}
                      </div>
                      <div className="text-sm text-kumo-subtle">
                        {l.resources.resourceType?.name ?? 'sem tipo'} ·{' '}
                        {l.resources.kind === 'ANSIBLE' ? 'tarefas Ansible' : `${l.resources.codeSnippet?.length ?? 0} comando(s)`}
                      </div>
                    </div>
                  </div>
                  <div className="flex gap-1">
                    <Button
                      variant="ghost"
                      size="sm"
                      icon={expanded === l.id ? <CaretDownIcon /> : <CaretRightIcon />}
                      onClick={() => setExpanded(expanded === l.id ? null : l.id)}
                    >
                      {expanded === l.id ? 'Ocultar' : l.resources.kind === 'ANSIBLE' ? 'Ver tarefas' : 'Ver comandos'}
                    </Button>
                    <Button variant="secondary-destructive" size="sm" onClick={() => setUnlinking(l)}>
                      Remover
                    </Button>
                  </div>
                </div>
                {!l.appliedAt && l.lastError && (
                  <div className="mt-2.5 ml-10">
                    <p className="mb-1 text-sm text-kumo-danger">
                      Falhou{l.failedAt && ` em ${formatDateTime(l.failedAt)}`}. Final da saída (corrija o recurso e use{' '}
                      <strong>Aplicar configuração</strong>):
                    </p>
                    <pre className="max-h-60 overflow-auto rounded-md border border-kumo-line bg-kumo-recessed px-3 py-2.5 font-mono text-xs whitespace-pre-wrap">
                      {l.lastError}
                    </pre>
                  </div>
                )}
                {expanded === l.id && (
                  <pre className="mt-2.5 ml-10 rounded-md border border-kumo-line bg-kumo-recessed px-3 py-2.5 font-mono text-xs whitespace-pre-wrap">
                    {l.resources.kind === 'ANSIBLE'
                      ? l.resources.ansibleTasks || '(sem tarefas)'
                      : (l.resources.codeSnippet ?? []).join('\n') || '(sem comandos)'}
                  </pre>
                )}
              </li>
            ))}
          </ol>
        )}
      </Card>

      <ConfirmDialog
        open={!!unlinking}
        title="Remover recurso da aplicação"
        message={
          <p>
            Remover <strong>{unlinking?.resources.name}</strong> desta aplicação? O recurso continua cadastrado.
            {mayHaveInfrastructure(app.status) && ' O que já foi instalado na VM não é desfeito.'}
          </p>
        }
        confirmLabel="Remover"
        danger
        busy={unlink.isPending}
        onConfirm={() => unlinking && unlink.mutate(unlinking.id)}
        onCancel={() => setUnlinking(null)}
      />
    </div>
  );
}
