package com.ifsp.gru.oficinas4.infra.automa_infra.core.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Registro de uma execução de provisionamento (deploy) ou de remoção (destroy)
 * de uma Application, com o log completo do Terraform.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Deployment {

    public static final String OPERATION_DEPLOY = "DEPLOY";
    public static final String OPERATION_DESTROY = "DESTROY";
    /** Só Ansible: aplica hostname, usuário, chaves e recursos pendentes na VM existente. */
    public static final String OPERATION_CONFIGURE = "CONFIGURE";

    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_SUCCEEDED = "SUCCEEDED";
    public static final String STATUS_FAILED = "FAILED";

    private Long id;
    private Long applicationId;
    private String operation;
    private String status;
    private Long triggeredById;
    private String ipAddress;
    private String errorMessage;
    private String log;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;

    public static Deployment start(Long applicationId, String operation, Long userId) {
        return Deployment.builder()
                .applicationId(applicationId)
                .operation(operation)
                .status(STATUS_RUNNING)
                .triggeredById(userId)
                .startedAt(LocalDateTime.now())
                .build();
    }
}
