package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.applicationResource.dto;


import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.application.dto.ApplicationResponse;
import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.resource.dto.ResourceResponse;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ApplicationResourceResponse {
    private Long id;
    private LocalDateTime addedAt;
    /** Nulo = ainda não aplicado na VM atual. */
    private LocalDateTime appliedAt;
    /** Saída da última tentativa com falha (o recurso segue pendente). */
    private String lastError;
    private LocalDateTime failedAt;


    private ApplicationResponse application;
    private ResourceResponse resources;
}