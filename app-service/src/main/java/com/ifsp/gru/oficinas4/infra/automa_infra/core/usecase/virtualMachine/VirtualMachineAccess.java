package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.virtualMachine;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.VirtualMachine;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.virtualMachine.VirtualMachinePort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ForbiddenException;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Localiza uma VM gerida pelo sistema e verifica o acesso:
 * administrador acessa qualquer uma (inclusive órfãs); usuário só a VM da própria aplicação.
 * VMs não criadas pelo sistema (sem a tag api-created) ou templates respondem 404, para qualquer papel.
 */
@Component
@RequiredArgsConstructor
public class VirtualMachineAccess {

    private final VirtualMachinePort virtualMachinePort;
    private final ApplicationRepositoryPort applicationRepository;
    private final AccessPolicy accessPolicy;

    public ListVirtualMachinesUseCase.Entry find(int vmid, Long userId) {
        VirtualMachine vm = virtualMachinePort.listAll().stream()
                .filter(v -> v.vmid() == vmid && v.managed() && !v.template())
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("VM não encontrada: " + vmid));
        Application app = applicationRepository.findByVmId(vmid).orElse(null);

        if (!accessPolicy.isAdmin()) {
            if (app == null) {
                // Não revela VMs de outros usuários nem órfãs
                throw new ResourceNotFoundException("VM não encontrada: " + vmid);
            }
            if (!accessPolicy.canAccess(app.getCreatedById(), userId)) {
                throw new ForbiddenException("Você não tem permissão sobre esta VM.");
            }
        }
        return new ListVirtualMachinesUseCase.Entry(vm, app);
    }
}
