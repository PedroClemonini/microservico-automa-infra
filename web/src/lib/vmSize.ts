import type { VmSize } from '../types';

// Mesmas faixas do VmSize no backend
export const VM_LIMITS = {
  cpu: { min: 1, max: 16 },
  memoryMb: { min: 512, max: 65536 },
  diskGb: { min: 20, max: 1000 },
} as const;

/** Padrão de novas aplicações (VmSize.DEFAULT). */
export const DEFAULT_VM_SIZE: VmSize = { cpuCores: 2, memoryMb: 2048, diskGb: 20 };

export const CPU_OPTIONS = [1, 2, 3, 4, 6, 8, 12, 16];
export const MEMORY_OPTIONS_MB = [512, 1024, 2048, 3072, 4096, 6144, 8192, 12288, 16384, 24576, 32768, 49152, 65536];

export function formatMemory(mb: number): string {
  if (mb < 1024) return `${mb} MB`;
  const gb = mb / 1024;
  return `${Number.isInteger(gb) ? gb : gb.toFixed(1)} GB`;
}

export function formatVmSize(s: VmSize): string {
  return `${s.cpuCores} vCPU · ${formatMemory(s.memoryMb)} · ${s.diskGb} GB de disco`;
}

export const ZERO_SIZE: VmSize = { cpuCores: 0, memoryMb: 0, diskGb: 0 };

export function addSize(a: VmSize, b: VmSize, sign = 1): VmSize {
  return {
    cpuCores: a.cpuCores + sign * b.cpuCores,
    memoryMb: a.memoryMb + sign * b.memoryMb,
    diskGb: a.diskGb + sign * b.diskGb,
  };
}

export function exceeds(used: VmSize, limit: VmSize): boolean {
  return used.cpuCores > limit.cpuCores || used.memoryMb > limit.memoryMb || used.diskGb > limit.diskGb;
}
