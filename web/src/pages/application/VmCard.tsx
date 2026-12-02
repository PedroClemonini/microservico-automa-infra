import { useQuery } from '@tanstack/react-query';
import { Banner } from '@cloudflare/kumo';
import { InfoIcon } from '@phosphor-icons/react';
import { ApiError, errorMessage } from '../../api/client';
import { virtualMachinesApi } from '../../api/endpoints';
import { Card, Details, ToneBadge } from '../../components/ui';
import { VmPowerControl } from '../../components/VmPowerControl';
import { formatBytes, formatUptime } from '../../lib/format';
import { isBusy, vmStatusInfo } from '../../lib/status';
import { formatVmSize } from '../../lib/vmSize';
import type { Application } from '../../types';

/** Estado da VM no Proxmox e botão Ligar/Desligar (dono da aplicação ou administrador). */
export function VmCard({ app }: { app: Application }) {
  const vmid = app.vmId;
  const query = useQuery({
    queryKey: ['virtual-machine', vmid],
    queryFn: () => virtualMachinesApi.get(vmid as number),
    enabled: vmid != null,
    refetchInterval: 15000,
    retry: false,
  });

  if (vmid == null) return null;

  if (query.isError) {
    const notFound = query.error instanceof ApiError && query.error.status === 404;
    return (
      <Card title="Máquina virtual">
        <p className="text-kumo-subtle">
          {notFound
            ? `A VM ${vmid} não foi encontrada no Proxmox. Ela pode ter sido removida fora do sistema; faça um novo deploy para recriá-la.`
            : errorMessage(query.error)}
        </p>
      </Card>
    );
  }

  const vm = query.data;
  const info = vm ? vmStatusInfo(vm.status) : null;
  const running = vm?.status === 'running';
  // Recursos salvos na aplicação diferentes dos da VM: falta reimplantar
  const GiB = 1024 ** 3;
  const outdated =
    !!vm &&
    !isBusy(app.status) &&
    (vm.cpus !== app.cpuCores ||
      Math.round(vm.maxMemoryBytes / 1024 ** 2) !== app.memoryMb ||
      (vm.maxDiskBytes > 0 && Math.round(vm.maxDiskBytes / GiB) !== app.diskGb));

  return (
    <Card
      title={
        <span className="flex flex-wrap items-center justify-between gap-3">
          <span className="flex items-center gap-2">
            Máquina virtual {info && <ToneBadge tone={info.tone}>{info.label}</ToneBadge>}
          </span>
          {vm && <VmPowerControl vm={vm} size="base" disabled={isBusy(app.status)} />}
        </span>
      }
    >
      {outdated && (
        <Banner
          className="mb-4"
          size="sm"
          icon={<InfoIcon weight="fill" />}
          description={`Os recursos foram alterados para ${formatVmSize(app)}. Faça o deploy (Reimplantar) para aplicar na VM.`}
        />
      )}
      {!vm ? (
        <p className="text-kumo-subtle">Consultando o Proxmox...</p>
      ) : (
        <Details
          items={[
            { label: 'VMID', value: String(vm.vmid), mono: true },
            { label: 'Nome', value: vm.name ?? '—', mono: true },
            { label: 'Nó', value: vm.node ?? '—' },
            { label: 'CPU', value: `${vm.cpus} vCPU${running ? ` · ${Math.round(vm.cpuUsage * 100)}%` : ''}` },
            {
              label: 'Memória',
              value: running ? `${formatBytes(vm.memoryBytes)} / ${formatBytes(vm.maxMemoryBytes)}` : formatBytes(vm.maxMemoryBytes),
            },
            { label: 'Disco', value: formatBytes(vm.maxDiskBytes) },
            { label: 'Ligada há', value: running ? formatUptime(vm.uptimeSeconds) : '—' },
          ]}
        />
      )}
    </Card>
  );
}
