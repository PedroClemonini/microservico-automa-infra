import { useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Banner, Table } from '@cloudflare/kumo';
import { WarningCircleIcon } from '@phosphor-icons/react';
import { errorMessage } from '../../api/client';
import { applicationsApi } from '../../api/endpoints';
import { LogViewer } from '../../components/LogViewer';
import { Modal } from '../../components/Modal';
import { DeploymentStatusBadge, EmptyState, ErrorState, Pagination, Spinner, TableCard } from '../../components/ui';
import { formatDateTime, formatDuration } from '../../lib/format';
import { OPERATION_LABEL } from '../../lib/status';
import type { Application, Deployment } from '../../types';

const PAGE_SIZE = 10;

export function HistoryTab({ app }: { app: Application }) {
  const [page, setPage] = useState(0);
  const [open, setOpen] = useState<Deployment | null>(null);

  const query = useQuery({
    queryKey: ['deployments', app.id, page],
    queryFn: () => applicationsApi.deployments(app.id, page, PAGE_SIZE),
    placeholderData: keepPreviousData,
  });

  if (query.isPending) return <Spinner />;
  if (query.isError) return <ErrorState message={errorMessage(query.error)} onRetry={() => query.refetch()} />;

  const items = query.data.content;

  return (
    <>
      <TableCard>
        {items.length === 0 ? (
          <EmptyState title="Nenhuma execução ainda" description="Cada deploy ou remoção aparece aqui com o log completo do Terraform." />
        ) : (
          <Table>
            <Table.Header>
              <Table.Row>
                <Table.Head>Operação</Table.Head>
                <Table.Head>Resultado</Table.Head>
                <Table.Head>Início</Table.Head>
                <Table.Head>Duração</Table.Head>
                <Table.Head>IP</Table.Head>
              </Table.Row>
            </Table.Header>
            <Table.Body>
              {items.map((d) => (
                <Table.Row key={d.id} className="cursor-pointer hover:bg-kumo-tint" onClick={() => setOpen(d)}>
                  <Table.Cell className="font-semibold">{OPERATION_LABEL[d.operation]} #{d.id}</Table.Cell>
                  <Table.Cell><DeploymentStatusBadge status={d.status} /></Table.Cell>
                  <Table.Cell>{formatDateTime(d.startedAt)}</Table.Cell>
                  <Table.Cell>{d.status === 'RUNNING' ? '—' : formatDuration(d.startedAt, d.finishedAt)}</Table.Cell>
                  <Table.Cell className="font-mono text-sm">{d.ipAddress ?? '—'}</Table.Cell>
                </Table.Row>
              ))}
            </Table.Body>
          </Table>
        )}
      </TableCard>
      <Pagination page={page} pageSize={PAGE_SIZE} totalElements={query.data.totalElements} onChange={setPage} />
      {open && <DeploymentModal app={app} deployment={open} onClose={() => setOpen(null)} />}
    </>
  );
}

function DeploymentModal({ app, deployment, onClose }: { app: Application; deployment: Deployment; onClose: () => void }) {
  const detail = useQuery({
    queryKey: ['deployment', app.id, deployment.id],
    queryFn: () => applicationsApi.deployment(app.id, deployment.id),
  });

  return (
    <Modal open size="xl" title={`${OPERATION_LABEL[deployment.operation]} #${deployment.id}`} onClose={onClose}>
      <div className="mb-3.5 flex flex-wrap items-center gap-x-5 gap-y-2 text-sm text-kumo-subtle">
        <DeploymentStatusBadge status={deployment.status} />
        <span>Início: {formatDateTime(deployment.startedAt)}</span>
        <span>Fim: {formatDateTime(deployment.finishedAt)}</span>
        {deployment.ipAddress && <span className="font-mono">IP: {deployment.ipAddress}</span>}
      </div>
      {deployment.errorMessage && (
        <Banner className="mb-3.5" size="sm" variant="error" icon={<WarningCircleIcon weight="fill" />} description={deployment.errorMessage} />
      )}
      {detail.isPending ? (
        <Spinner label="Carregando log..." />
      ) : detail.isError ? (
        <ErrorState message={errorMessage(detail.error)} />
      ) : (
        <LogViewer
          lines={detail.data.log ? detail.data.log.replace(/\n$/, '').split('\n') : []}
          emptyText={deployment.status === 'RUNNING' ? 'O log é salvo quando a execução termina.' : 'Sem log registrado.'}
        />
      )}
    </Modal>
  );
}
