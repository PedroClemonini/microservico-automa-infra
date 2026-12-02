import { Meter } from '@cloudflare/kumo';
import { formatMemory } from '../lib/vmSize';
import type { VmSize } from '../types';

function pct(used: number, limit: number): number {
  if (limit <= 0) return used > 0 ? 100 : 0;
  return Math.min(100, Math.round((used / limit) * 100));
}

/** Uso x limite de CPU, memória e disco (soma das VMs de todas as aplicações). */
export function QuotaMeters({ used, limit }: { used: VmSize; limit: VmSize }) {
  const rows = [
    { label: 'CPU', used: used.cpuCores, limit: limit.cpuCores, text: `${used.cpuCores} / ${limit.cpuCores} vCPU` },
    { label: 'Memória', used: used.memoryMb, limit: limit.memoryMb, text: `${formatMemory(used.memoryMb)} / ${formatMemory(limit.memoryMb)}` },
    { label: 'Disco', used: used.diskGb, limit: limit.diskGb, text: `${used.diskGb} / ${limit.diskGb} GB` },
  ];
  return (
    <div className="grid gap-4 sm:grid-cols-3">
      {rows.map((r) => (
        <Meter
          key={r.label}
          label={r.label}
          value={pct(r.used, r.limit)}
          customValue={r.text}
          indicatorClassName={r.used > r.limit ? 'bg-kumo-danger' : undefined}
        />
      ))}
    </div>
  );
}
