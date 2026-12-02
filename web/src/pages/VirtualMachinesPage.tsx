import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Badge, Input, RefreshButton, Select, Table } from '@cloudflare/kumo';
import { MagnifyingGlassIcon } from '@phosphor-icons/react';
import { errorMessage } from '../api/client';
import { virtualMachinesApi } from '../api/endpoints';
import { formatBytes, formatUptime } from '../lib/format';
import { isBusy, vmStatusInfo } from '../lib/status';
import type { VirtualMachine } from '../types';
import { EmptyState, ErrorState, PageHeader, Spinner, StatusBadge, TableCard, ToneBadge } from '../components/ui';
import { VmPowerControl } from '../components/VmPowerControl';

const ALL = 'all';
const STATUS_ITEMS: Record<string, string> = {
  [ALL]: 'Todos os status',
  running: 'Em execução',
  stopped: 'Paradas',
};
/** Tags que o próprio sistema coloca nas VMs: não precisam aparecer como etiqueta. */
const SYSTEM_TAGS = new Set(['api-created', 'terraform']);

function percent(part: number, total: number): string {
  if (!total) return '';
  return `${Math.round((part / total) * 100)}%`;
}

export function VirtualMachinesPage() {
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState(ALL);
  const [node, setNode] = useState(ALL);

  const query = useQuery({
    queryKey: ['virtual-machines'],
    queryFn: virtualMachinesApi.list,
    // Uso de CPU/memória muda o tempo todo: atualiza enquanto a página está aberta
    refetchInterval: 15000,
    retry: false,
  });

  const isAdmin = query.data?.scope === 'ALL';
  const all = query.data?.items ?? [];

  const nodes = useMemo(() => [...new Set(all.map((vm) => vm.node).filter((n): n is string => !!n))].sort(), [all]);
  const nodeItems = useMemo(
    () => ({ [ALL]: 'Todos os nós', ...Object.fromEntries(nodes.map((n) => [n, n])) }),
    [nodes],
  );

  const vms = useMemo(() => {
    const term = search.trim().toLowerCase();
    return all.filter((vm) => {
      if (status !== ALL && vm.status !== status) return false;
      if (node !== ALL && vm.node !== node) return false;
      if (!term) return true;
      return [String(vm.vmid), vm.name, vm.applicationName, vm.ownerName, vm.ownerEmail, ...vm.tags].some((v) =>
        (v ?? '').toLowerCase().includes(term),
      );
    });
  }, [all, search, status, node]);

  const running = vms.filter((vm) => vm.status === 'running').length;
  const orphans = all.filter((vm) => !vm.applicationId).length;
  const filtered = !!search || status !== ALL || node !== ALL;

  return (
    <>
      <PageHeader
        title="Máquinas virtuais"
        subtitle={
          isAdmin
            ? 'Todas as VMs criadas pelo sistema no Proxmox, de todos os usuários. Ligue ou desligue aqui; para recriar ou remover, use a aplicação dona.'
            : 'VMs criadas pelos deploys das suas aplicações. Ligue ou desligue aqui; para recriar ou remover, use a aplicação.'
        }
        actions={
          <RefreshButton aria-label="Atualizar lista de VMs" loading={query.isFetching} onClick={() => query.refetch()} />
        }
      />

      <div className="mb-4 flex flex-wrap items-center gap-2.5">
        <div className="relative w-full max-w-xs">
          <MagnifyingGlassIcon className="pointer-events-none absolute top-1/2 left-2.5 -translate-y-1/2 text-kumo-subtle" size={16} />
          <Input
            className="w-full pl-8"
            type="search"
            placeholder={isAdmin ? 'Buscar por VM, aplicação ou dono...' : 'Buscar por VM ou aplicação...'}
            aria-label="Buscar VMs"
            passwordManagerIgnore
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
        </div>
        <Select
          className="w-44"
          aria-label="Filtrar por status"
          value={status}
          items={STATUS_ITEMS}
          onValueChange={(v) => setStatus(v ? String(v) : ALL)}
        />
        {nodes.length > 1 && (
          <Select
            className="w-44"
            aria-label="Filtrar por nó"
            value={node}
            items={nodeItems}
            onValueChange={(v) => setNode(v ? String(v) : ALL)}
          />
        )}
      </div>

      <TableCard>
        {query.isPending ? (
          <Spinner label="Consultando o Proxmox..." />
        ) : query.isError ? (
          <ErrorState message={errorMessage(query.error)} onRetry={() => query.refetch()} />
        ) : vms.length === 0 ? (
          <EmptyState
            title={filtered ? 'Nenhuma VM encontrada' : 'Nenhuma VM ainda'}
            description={filtered ? 'Tente outro filtro.' : 'As VMs aparecem aqui depois do deploy de uma aplicação.'}
          />
        ) : (
          <div className="overflow-x-auto">
            <Table>
              <Table.Header>
                <Table.Row>
                  <Table.Head>VMID</Table.Head>
                  <Table.Head>VM</Table.Head>
                  <Table.Head>Status</Table.Head>
                  <Table.Head>Aplicação</Table.Head>
                  {isAdmin && <Table.Head>Dono</Table.Head>}
                  {nodes.length > 1 && <Table.Head>Nó</Table.Head>}
                  <Table.Head>CPU</Table.Head>
                  <Table.Head>Memória</Table.Head>
                  <Table.Head>Disco</Table.Head>
                  <Table.Head>Uptime</Table.Head>
                  <Table.Head>Energia</Table.Head>
                </Table.Row>
              </Table.Header>
              <Table.Body>
                {vms.map((vm) => (
                  <VmRow key={vm.vmid} vm={vm} showOwner={isAdmin} showNode={nodes.length > 1} />
                ))}
              </Table.Body>
            </Table>
          </div>
        )}
      </TableCard>

      {vms.length > 0 && (
        <p className="mt-3 text-sm text-kumo-subtle">
          {vms.length} {vms.length === 1 ? 'VM' : 'VMs'} · {running} em execução
          {isAdmin && orphans > 0 && ` · ${orphans} sem aplicação (órfãs: remova pelo Proxmox)`} · atualiza a cada 15 s
        </p>
      )}
    </>
  );
}

function VmRow({ vm, showOwner, showNode }: { vm: VirtualMachine; showOwner: boolean; showNode: boolean }) {
  const info = vmStatusInfo(vm.status);
  const isRunning = vm.status === 'running';
  const tags = vm.tags.filter((t) => !SYSTEM_TAGS.has(t));

  return (
    <Table.Row>
      <Table.Cell className="font-mono text-sm">{vm.vmid}</Table.Cell>
      <Table.Cell>
        <div className="font-semibold whitespace-nowrap">{vm.name ?? '—'}</div>
        {tags.length > 0 && (
          <div className="mt-1 flex flex-wrap gap-1">
            {tags.map((t) => (
              <Badge key={t} variant="neutral">{t}</Badge>
            ))}
          </div>
        )}
      </Table.Cell>
      <Table.Cell>
        <ToneBadge tone={info.tone}>{info.label}</ToneBadge>
      </Table.Cell>
      <Table.Cell className="text-sm">
        {vm.applicationId ? (
          <div className="flex flex-col items-start gap-1">
            <Link className="font-medium whitespace-nowrap text-kumo-link hover:underline" to={`/applications/${vm.applicationId}`}>
              {vm.applicationName}
            </Link>
            {vm.applicationStatus && <StatusBadge status={vm.applicationStatus} />}
          </div>
        ) : (
          <span className="whitespace-nowrap text-kumo-subtle" title="A aplicação que criou esta VM não existe mais ou nunca gravou o VMID">
            Sem aplicação (órfã)
          </span>
        )}
      </Table.Cell>
      {showOwner && (
        <Table.Cell className="text-sm">
          {vm.ownerName || vm.ownerEmail ? (
            <>
              <div className="whitespace-nowrap">{vm.ownerName ?? vm.ownerEmail}</div>
              {vm.ownerName && vm.ownerEmail && <div className="text-xs text-kumo-subtle">{vm.ownerEmail}</div>}
            </>
          ) : (
            <span className="text-kumo-subtle">—</span>
          )}
        </Table.Cell>
      )}
      {showNode && <Table.Cell className="text-sm whitespace-nowrap">{vm.node ?? '—'}</Table.Cell>}
      <Table.Cell className="text-sm whitespace-nowrap">
        {vm.cpus} vCPU
        {isRunning && <span className="text-kumo-subtle"> · {Math.round(vm.cpuUsage * 100)}%</span>}
      </Table.Cell>
      <Table.Cell className="text-sm whitespace-nowrap">
        {isRunning ? (
          <>
            {formatBytes(vm.memoryBytes)} / {formatBytes(vm.maxMemoryBytes)}
            <span className="text-kumo-subtle"> · {percent(vm.memoryBytes, vm.maxMemoryBytes)}</span>
          </>
        ) : (
          formatBytes(vm.maxMemoryBytes)
        )}
      </Table.Cell>
      <Table.Cell className="text-sm whitespace-nowrap">{formatBytes(vm.maxDiskBytes)}</Table.Cell>
      <Table.Cell className="text-sm whitespace-nowrap">{isRunning ? formatUptime(vm.uptimeSeconds) : '—'}</Table.Cell>
      <Table.Cell>
        <VmPowerControl vm={vm} disabled={!!vm.applicationStatus && isBusy(vm.applicationStatus)} />
      </Table.Cell>
    </Table.Row>
  );
}
