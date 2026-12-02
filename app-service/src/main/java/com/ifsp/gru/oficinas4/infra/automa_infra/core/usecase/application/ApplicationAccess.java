package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ForbiddenException;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ResourceNotFoundException;

/** Busca uma aplicação garantindo que pertence ao usuário solicitante. */
final class ApplicationAccess {

    private ApplicationAccess() {
    }

    static Application findOwned(ApplicationRepositoryPort repository, Long applicationId, Long userId, String action) {
        Application app = repository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application não encontrada: " + applicationId));
        if (!userId.equals(app.getCreatedById())) {
            throw new ForbiddenException("Você não tem permissão para " + action + " esta aplicação.");
        }
        return app;
    }
}
