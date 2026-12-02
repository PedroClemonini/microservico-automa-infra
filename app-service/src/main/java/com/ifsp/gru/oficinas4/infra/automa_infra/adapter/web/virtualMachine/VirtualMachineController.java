package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.virtualMachine;

import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.virtualMachine.dto.VirtualMachineListResponse;
import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.virtualMachine.dto.VirtualMachineResponse;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.virtualMachine.GetVirtualMachineUseCase;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.virtualMachine.ListVirtualMachinesUseCase;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.virtualMachine.PowerVirtualMachineUseCase;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.UnauthorizedException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** VMs geridas pelo sistema: leitura e ligar/desligar. Recriar/remover continua pela aplicação (deploy / destroy). */
@RestController
@RequestMapping("/api/virtual-machines")
@RequiredArgsConstructor
public class VirtualMachineController {

    private final ListVirtualMachinesUseCase listUseCase;
    private final GetVirtualMachineUseCase getUseCase;
    private final PowerVirtualMachineUseCase powerUseCase;

    @GetMapping
    public ResponseEntity<VirtualMachineListResponse> list(Authentication authentication) {
        ListVirtualMachinesUseCase.Result result = listUseCase.execute(userId(authentication));
        return ResponseEntity.ok(new VirtualMachineListResponse(
                result.scope().name(),
                result.entries().stream().map(VirtualMachineResponse::from).toList()
        ));
    }

    @GetMapping("/{vmid}")
    public ResponseEntity<VirtualMachineResponse> get(@PathVariable int vmid, Authentication authentication) {
        return ResponseEntity.ok(VirtualMachineResponse.from(getUseCase.execute(vmid, userId(authentication))));
    }

    /** Liga a VM. 202: o Proxmox executa em segundo plano. */
    @PostMapping("/{vmid}/start")
    public ResponseEntity<Void> start(@PathVariable int vmid, Authentication authentication) {
        powerUseCase.execute(vmid, PowerVirtualMachineUseCase.Action.START, userId(authentication));
        return ResponseEntity.accepted().build();
    }

    /** Desliga a VM (gracioso, forçado após 120 s). 202: o Proxmox executa em segundo plano. */
    @PostMapping("/{vmid}/shutdown")
    public ResponseEntity<Void> shutdown(@PathVariable int vmid, Authentication authentication) {
        powerUseCase.execute(vmid, PowerVirtualMachineUseCase.Action.SHUTDOWN, userId(authentication));
        return ResponseEntity.accepted().build();
    }

    private static Long userId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Long userId)) {
            throw new UnauthorizedException("Usuário não autenticado.");
        }
        return userId;
    }
}
