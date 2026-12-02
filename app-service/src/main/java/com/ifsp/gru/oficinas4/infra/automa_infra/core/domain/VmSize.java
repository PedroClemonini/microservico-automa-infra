package com.ifsp.gru.oficinas4.infra.automa_infra.core.domain;

import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;

/**
 * Recursos de uma VM (ou de uma cota): vCPUs, memória em MB e disco em GB.
 */
public record VmSize(int cpuCores, int memoryMb, int diskGb) {

    /** Tamanho que era fixo no gerador do Terraform: vale para aplicações criadas antes deste campo. */
    public static final VmSize LEGACY = new VmSize(4, 4096, 20);
    /** Padrão para novas aplicações. */
    public static final VmSize DEFAULT = new VmSize(2, 2048, 20);

    public static final int MIN_CPU = 1;
    public static final int MAX_CPU = 16;
    public static final int MIN_MEMORY_MB = 512;
    public static final int MAX_MEMORY_MB = 65536;
    /** Disco do template clonado: não dá para criar a VM com menos. */
    public static final int MIN_DISK_GB = 20;
    public static final int MAX_DISK_GB = 1000;

    public static final VmSize ZERO = new VmSize(0, 0, 0);

    public VmSize plus(VmSize other) {
        return new VmSize(cpuCores + other.cpuCores, memoryMb + other.memoryMb, diskGb + other.diskGb);
    }

    /** Completa os campos ausentes com os de {@code fallback}. */
    public static VmSize of(Integer cpuCores, Integer memoryMb, Integer diskGb, VmSize fallback) {
        return new VmSize(
                cpuCores != null ? cpuCores : fallback.cpuCores,
                memoryMb != null ? memoryMb : fallback.memoryMb,
                diskGb != null ? diskGb : fallback.diskGb);
    }

    /** Limites por VM (o Proxmox e o template impõem mínimos; os máximos evitam pedidos absurdos). */
    public VmSize validatedForVm() {
        if (cpuCores < MIN_CPU || cpuCores > MAX_CPU) {
            throw new BusinessException("A VM deve ter entre " + MIN_CPU + " e " + MAX_CPU + " vCPUs.");
        }
        if (memoryMb < MIN_MEMORY_MB || memoryMb > MAX_MEMORY_MB) {
            throw new BusinessException("A memória da VM deve ficar entre " + MIN_MEMORY_MB + " MB e " + (MAX_MEMORY_MB / 1024) + " GB.");
        }
        if (diskGb < MIN_DISK_GB || diskGb > MAX_DISK_GB) {
            throw new BusinessException("O disco da VM deve ficar entre " + MIN_DISK_GB + " e " + MAX_DISK_GB + " GB.");
        }
        return this;
    }
}
