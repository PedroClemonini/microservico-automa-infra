package com.ifsp.gru.oficinas4.infra.automa_infra.core.domain;

import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApplicationResource {

    private Long id;

    private Application application;

    private Resource resources;

    private LocalDateTime addedAt = LocalDateTime.now();

    /** Quando os comandos do recurso rodaram com sucesso na VM atual (pelo Ansible). Nulo = pendente ou falhou. */
    private LocalDateTime appliedAt;

    /** Saída da última tentativa que falhou (nulo = não falhou). Um recurso com falha continua pendente. */
    private String lastError;

    /** Quando foi a última tentativa que falhou. */
    private LocalDateTime failedAt;

}
