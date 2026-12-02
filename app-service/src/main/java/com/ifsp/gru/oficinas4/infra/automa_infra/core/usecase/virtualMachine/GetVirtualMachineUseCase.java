package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.virtualMachine;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GetVirtualMachineUseCase {

    private final VirtualMachineAccess access;

    @Transactional(readOnly = true)
    public ListVirtualMachinesUseCase.Entry execute(int vmid, Long userId) {
        return access.find(vmid, userId);
    }
}
