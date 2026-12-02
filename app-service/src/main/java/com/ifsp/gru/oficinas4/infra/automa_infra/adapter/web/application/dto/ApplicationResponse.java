package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.application.dto;



import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.OperatingSystem;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ApplicationResponse {

    private Long id;
    private String name;
    private String description;
    private String status;
    private String sshUser;
    // Chaves públicas não são segredo: o front mostra e permite editar
    private String sshPublicKeys;
    private OperatingSystem operatingSystem;
    /** Hostname escolhido (nulo = usa vmName). */
    private String hostname;
    /** Nome da VM no Proxmox (app-<id>-<nome>). */
    private String vmName;
    private String ipAddress;
    private Integer vmId;
    /** A VM aceita "Aplicar configuração" (Ansible). */
    private boolean managementEnabled;
    private Integer cpuCores;
    private Integer memoryMb;
    private Integer diskGb;
    private UserSummary createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime lastDeployedAt;

    @Data
    public static class UserSummary {
        private Long id;
        private String name;
        private String email;
    }
}