package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ResourceNotFoundException;

/** Busca uma aplicação garantindo que o solicitante é o dono ou administrador. */
final class ApplicationAccess {

    private ApplicationAccess() {
    }

    static Application findAccessible(ApplicationRepositoryPort repository, AccessPolicy policy,
                                      Long applicationId, Long userId, String action) {
        Application app = repository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application não encontrada: " + applicationId));
        policy.requireAccess(app.getCreatedById(), userId, "Você não tem permissão para " + action + " esta aplicação.");
        return app;
    }
}
