package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.application.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment;
import lombok.Data;

import java.time.LocalDateTime;

/** Uma execução de deploy/destroy. O campo "log" só vem no detalhe, não na listagem. */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DeploymentResponse {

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

    public static DeploymentResponse from(Deployment d) {
        DeploymentResponse r = new DeploymentResponse();
        r.setId(d.getId());
        r.setApplicationId(d.getApplicationId());
        r.setOperation(d.getOperation());
        r.setStatus(d.getStatus());
        r.setTriggeredById(d.getTriggeredById());
        r.setIpAddress(d.getIpAddress());
        r.setErrorMessage(d.getErrorMessage());
        r.setLog(d.getLog());
        r.setStartedAt(d.getStartedAt());
        r.setFinishedAt(d.getFinishedAt());
        return r;
    }
}
