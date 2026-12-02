package com.ifsp.gru.oficinas4.infra.automa_infra.core.port.virtualMachine;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.VirtualMachine;

import java.util.List;

public interface VirtualMachinePort {

    /** Todas as VMs do cluster que o token do Proxmox pode ver (inclui templates). */
    List<VirtualMachine> listAll();

    /** Liga a VM (assíncrono no Proxmox). */
    void start(String node, int vmid);

    /** Desligamento gracioso (ACPI / guest agent); força o stop se não desligar a tempo. */
    void shutdown(String node, int vmid);
}
