package com.ifsp.gru.oficinas4.infra.automa_infra.core.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Application {

    private Long id;
    private String name;
    private String description;
    private String status;
    private Long createdById;
    private String createdByName;
    private String createdByEmail;
    private String sshUser;
    private String sshPassword;
    /** Chaves SSH públicas, uma por linha (ver {@link SshPublicKeys}). */
    private String sshPublicKeys;
    private OperatingSystem operatingSystem;
    /** Hostname da VM (cloud-init). Nulo = usa o nome da VM no Proxmox (ver {@link Hostnames}). */
    private String hostname;
    private String ipAddress;
    /** VMID no Proxmox, gravado após o deploy (vínculo com a tela de máquinas virtuais). */
    private Integer vmId;
    /**
     * A VM foi criada com o usuário de serviço do Ansible (chave de gerenciamento no cloud-init).
     * VMs anteriores ao Ansible ficam false até serem recriadas.
     */
    private Boolean managementEnabled;
    /** Recursos pedidos para a VM. Nulos em aplicações antigas: valem os de {@link VmSize#LEGACY}. */
    private Integer cpuCores;
    private Integer memoryMb;
    private Integer diskGb;
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt;
    private LocalDateTime lastDeployedAt;

    /** Recursos efetivos da VM (o que vai para o Terraform e conta na cota do dono). */
    public boolean isManageable() {
        return Boolean.TRUE.equals(managementEnabled) && vmId != null && ipAddress != null;
    }

    public VmSize vmSize() {
        return VmSize.of(cpuCores, memoryMb, diskGb, VmSize.LEGACY);
    }
}
