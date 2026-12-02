package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.virtualMachine;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.VirtualMachine;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.virtualMachine.VirtualMachinePort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Lista as VMs geridas pelo Terraform deste sistema (tag api-created). VMs criadas fora dele nunca aparecem.
 * - ADMIN: todas as VMs geridas, com a aplicação e o dono de cada uma.
 * - USER: só as VMs das próprias aplicações.
 * O vínculo VM↔aplicação é pelo VMID gravado no deploy (Application.vmId).
 */
@Service
@RequiredArgsConstructor
public class ListVirtualMachinesUseCase {

    public enum Scope { OWN, ALL }

    /** VM com a aplicação dona (null se a aplicação não existe mais / VM órfã). */
    public record Entry(VirtualMachine vm, Application application) {}

    public record Result(Scope scope, List<Entry> entries) {}

    private final VirtualMachinePort virtualMachinePort;
    private final ApplicationRepositoryPort applicationRepository;
    private final AccessPolicy accessPolicy;

    @Transactional(readOnly = true)
    public Result execute(Long userId) {
        boolean admin = accessPolicy.isAdmin();
        Page<Application> apps = admin
                ? applicationRepository.findAll(Pageable.unpaged())
                : applicationRepository.findByCreatedById(userId, Pageable.unpaged());
        Map<Integer, Application> appsByVmId = apps.stream()
                .filter(a -> a.getVmId() != null)
                .collect(Collectors.toMap(Application::getVmId, Function.identity(), (a, b) -> a));

        List<Entry> entries = virtualMachinePort.listAll().stream()
                .filter(vm -> !vm.template() && vm.managed())
                .map(vm -> new Entry(vm, appsByVmId.get(vm.vmid())))
                // Usuário comum: só o que é dele. Admin: inclusive VMs órfãs (aplicação apagada), para poder limpar
                .filter(e -> admin || e.application() != null)
                .sorted(Comparator.comparingInt(e -> e.vm().vmid()))
                .toList();
        return new Result(admin ? Scope.ALL : Scope.OWN, entries);
    }
}
