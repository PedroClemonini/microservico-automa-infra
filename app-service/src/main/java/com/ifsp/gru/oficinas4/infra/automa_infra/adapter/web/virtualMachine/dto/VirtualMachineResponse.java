package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.virtualMachine.dto;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.VirtualMachine;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.virtualMachine.ListVirtualMachinesUseCase;

import java.util.List;

public record VirtualMachineResponse(
        int vmid,
        String name,
        String node,
        String status,
        int cpus,
        double cpuUsage,
        long memoryBytes,
        long maxMemoryBytes,
        long maxDiskBytes,
        long uptimeSeconds,
        List<String> tags,
        /** Aplicação dona (null = VM órfã, a aplicação não existe mais ou nunca gravou o VMID). */
        Long applicationId,
        String applicationName,
        String applicationStatus,
        String ownerName,
        String ownerEmail
) {
    public static VirtualMachineResponse from(ListVirtualMachinesUseCase.Entry entry) {
        VirtualMachine vm = entry.vm();
        Application app = entry.application();
        return new VirtualMachineResponse(
                vm.vmid(), vm.name(), vm.node(), vm.status(),
                vm.cpus(), vm.cpuUsage(), vm.memoryBytes(), vm.maxMemoryBytes(), vm.maxDiskBytes(),
                vm.uptimeSeconds(), vm.tags(),
                app == null ? null : app.getId(),
                app == null ? null : app.getName(),
                app == null ? null : app.getStatus(),
                app == null ? null : app.getCreatedByName(),
                app == null ? null : app.getCreatedByEmail()
        );
    }
}
