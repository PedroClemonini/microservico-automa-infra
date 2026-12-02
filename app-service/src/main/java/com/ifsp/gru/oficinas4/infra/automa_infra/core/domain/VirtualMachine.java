package com.ifsp.gru.oficinas4.infra.automa_infra.core.domain;

import java.util.List;

/**
 * VM (QEMU) como o Proxmox a informa em /cluster/resources. Valores de uso são instantâneos.
 *
 * @param cpuUsage fração de 0 a 1 do total de vCPUs
 */
public record VirtualMachine(
        int vmid,
        String name,
        String node,
        String status,
        boolean template,
        int cpus,
        double cpuUsage,
        long memoryBytes,
        long maxMemoryBytes,
        long maxDiskBytes,
        long uptimeSeconds,
        List<String> tags
) {
    /** Tag que o gerador do Terraform coloca nas VMs criadas pelo sistema. */
    public static final String MANAGED_TAG = "api-created";

    /** Criada por este sistema (o gerador do Terraform marca as VMs com a tag api-created). */
    public boolean managed() {
        return tags != null && tags.contains(MANAGED_TAG);
    }
}
