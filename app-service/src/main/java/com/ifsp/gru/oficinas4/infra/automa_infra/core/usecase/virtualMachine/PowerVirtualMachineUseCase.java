package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.virtualMachine;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationStatus;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.VirtualMachine;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.virtualMachine.VirtualMachinePort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Liga ou desliga uma VM gerida pelo sistema.
 * Dono da aplicação: só a própria VM. Administrador: qualquer VM gerida (inclusive órfãs).
 * O Proxmox executa de forma assíncrona; o status novo aparece na próxima leitura.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PowerVirtualMachineUseCase {

    public enum Action { START, SHUTDOWN }

    private final VirtualMachineAccess access;
    private final VirtualMachinePort virtualMachinePort;

    @Transactional(readOnly = true)
    public void execute(int vmid, Action action, Long userId) {
        ListVirtualMachinesUseCase.Entry entry = access.find(vmid, userId);
        VirtualMachine vm = entry.vm();
        Application app = entry.application();

        if (app != null && ApplicationStatus.isBusy(app.getStatus())) {
            throw new BusinessException("A aplicação está com um deploy ou remoção em andamento. Aguarde terminar.");
        }
        boolean running = "running".equals(vm.status());
        if (action == Action.START && running) {
            throw new BusinessException("A VM já está ligada.");
        }
        if (action == Action.SHUTDOWN && !running) {
            throw new BusinessException("A VM já está desligada.");
        }

        log.info("Usuário {} pediu {} da VM {} ({})", userId, action, vmid, vm.name());
        if (action == Action.START) {
            virtualMachinePort.start(vm.node(), vmid);
        } else {
            virtualMachinePort.shutdown(vm.node(), vmid);
        }
    }
}
