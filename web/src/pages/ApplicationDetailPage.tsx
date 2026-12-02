import { useState } from 'react';
import { useParams, useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Banner, Button, Tabs } from '@cloudflare/kumo';
import { RocketLaunchIcon, ShieldCheckIcon, TrashIcon, WrenchIcon } from '@phosphor-icons/react';
import { errorMessage } from '../api/client';
import { useSession } from '../auth/AuthContext';
import { applicationsApi } from '../api/endpoints';
import { ConfirmDialog } from '../components/Modal';
import { useToast } from '../components/Toast';
import { BackLink, ErrorState, PageHeader, Spinner, StatusBadge } from '../components/ui';
import { isBusy, mayHaveInfrastructure } from '../lib/status';
import type { Application } from '../types';
import { OverviewTab } from './application/OverviewTab';
import { ResourcesTab } from './application/ResourcesTab';
import { HistoryTab } from './application/HistoryTab';
import { SettingsTab } from './application/SettingsTab';
import { TerminalTab } from './application/TerminalTab';

const TABS = [
  { value: 'overview', label: 'Visão geral' },
  { value: 'resources', label: 'Recursos' },
  { value: 'history', label: 'Histórico' },
  { value: 'terminal', label: 'Terminal' },
  { value: 'settings', label: 'Configurações' },
] as const;
export type TabId = (typeof TABS)[number]['value'];

export function ApplicationDetailPage() {
  const session = useSession();
  const id = Number(useParams().id);
  const [params, setParams] = useSearchParams();
  const tab = (TABS.find((t) => t.value === params.get('tab'))?.value ?? 'overview') as TabId;
  const setTab = (next: TabId) => setParams(next === 'overview' ? {} : { tab: next }, { replace: true });

  const toast = useToast();
  const queryClient = useQueryClient();
  const [confirmDestroy, setConfirmDestroy] = useState(false);

  const query = useQuery({
    queryKey: ['application', id],
    queryFn: () => applicationsApi.get(id),
    enabled: Number.isFinite(id),
    // Rede de segurança caso o WebSocket caia durante uma operação
    refetchInterval: (q) => (isBusy(q.state.data?.status) ? 5000 : false),
  });

  const onStarted = (app: Application, message: string) => {
    queryClient.setQueryData(['application', app.id], app);
    void queryClient.invalidateQueries({ queryKey: ['applications'] });
    void queryClient.invalidateQueries({ queryKey: ['deployments', app.id] });
    toast.info(message);
    setTab('overview');
  };

  const deploy = useMutation({
    mutationFn: () => applicationsApi.deploy(id),
    onSuccess: (app) => onStarted(app, 'Deploy iniciado. Acompanhe o progresso abaixo.'),
    onError: (err) => toast.error(errorMessage(err)),
  });

  const configure = useMutation({
    mutationFn: () => applicationsApi.configure(id),
    onSuccess: (app) => onStarted(app, 'Aplicando a configuração na VM. Acompanhe o progresso abaixo.'),
    onError: (err) => toast.error(errorMessage(err)),
  });

  const destroy = useMutation({
    mutationFn: () => applicationsApi.destroy(id),
    onSuccess: (app) => {
      setConfirmDestroy(false);
      onStarted(app, 'Remoção da infraestrutura iniciada.');
    },
    onError: (err) => {
      setConfirmDestroy(false);
      toast.error(errorMessage(err));
    },
  });

  if (query.isPending) return <Spinner />;
  if (query.isError) {
    return (
      <>
        <BackLink to="/applications">Aplicações</BackLink>
        <ErrorState message={errorMessage(query.error)} onRetry={() => query.refetch()} />
      </>
    );
  }

  const app = query.data;
  const owner = app.createdBy;
  const foreign = session.isAdmin && !!owner && owner.id !== session.user.id;
  const busy = isBusy(app.status);
  const hasInfra = mayHaveInfrastructure(app.status);

  return (
    <>
      <PageHeader
        back={<BackLink to="/applications">Aplicações</BackLink>}
        title={
          <>
            {app.name} <StatusBadge status={app.status} />
          </>
        }
        subtitle={app.description || undefined}
        actions={
          <>
            {hasInfra && (
              <Button icon={<TrashIcon />} disabled={busy || destroy.isPending} onClick={() => setConfirmDestroy(true)}>
                Remover infraestrutura
              </Button>
            )}
            {hasInfra && app.vmId != null && (
              <Button
                icon={<WrenchIcon />}
                loading={configure.isPending}
                disabled={busy || !app.managementEnabled || app.status !== 'DEPLOYED'}
                title={
                  app.managementEnabled
                    ? 'Aplica hostname, usuário, senha, chaves SSH e recursos pendentes na VM, sem recriá-la (Ansible).'
                    : 'Esta VM foi criada antes do gerenciamento por Ansible: remova a infraestrutura e faça o deploy para habilitar.'
                }
                onClick={() => configure.mutate()}
              >
                Aplicar configuração
              </Button>
            )}
            <Button variant="primary" icon={<RocketLaunchIcon />} loading={deploy.isPending} disabled={busy} onClick={() => deploy.mutate()}>
              {busy ? 'Operação em andamento...' : hasInfra ? 'Reimplantar' : 'Fazer deploy'}
            </Button>
          </>
        }
      />

      {foreign && (
        <Banner
          className="mb-4"
          variant="default"
          icon={<ShieldCheckIcon weight="fill" />}
          description={`Aplicação de ${owner.name ?? owner.email ?? 'outro usuário'}${owner.email && owner.name ? ` (${owner.email})` : ''}. Você está acessando como administrador.`}
        />
      )}

      <Tabs
        className="mb-5"
        variant="underline"
        tabs={TABS.map((t) => ({ value: t.value, label: t.label }))}
        value={tab}
        onValueChange={(v) => setTab(v as TabId)}
      />

      {tab === 'overview' && <OverviewTab app={app} onOpenTab={setTab} />}
      {tab === 'resources' && <ResourcesTab app={app} />}
      {tab === 'history' && <HistoryTab app={app} />}
      {tab === 'settings' && <SettingsTab app={app} />}
      {tab === 'terminal' && <TerminalTab app={app} />}

      <ConfirmDialog
        open={confirmDestroy}
        title="Remover infraestrutura"
        message={
          <>
            <p>
              Isso executa <code className="font-mono text-sm">terraform destroy</code> e <strong>apaga a VM</strong> de{' '}
              <strong>{app.name}</strong> no Proxmox, com todos os dados dela.
            </p>
            <p>A aplicação e seus recursos continuam cadastrados; você pode fazer um novo deploy depois.</p>
          </>
        }
        confirmLabel="Remover VM"
        danger
        busy={destroy.isPending}
        onConfirm={() => destroy.mutate()}
        onCancel={() => setConfirmDestroy(false)}
      />
    </>
  );
}
