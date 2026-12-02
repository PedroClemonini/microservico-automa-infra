package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.security.CurrentUserPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ForbiddenException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Regras de acesso:
 * - ADMIN: gerencia tipos de recurso e recursos, vê e edita todas as aplicações e VMs.
 * - USER: cria e edita só as próprias aplicações; usa o catálogo de recursos ativos.
 */
@Component
@RequiredArgsConstructor
public class AccessPolicy {

    private final CurrentUserPort currentUser;

    public boolean isAdmin() {
        return currentUser.isAdmin();
    }

    /** Dono do registro ou administrador. */
    public boolean canAccess(Long ownerId, Long requestingUserId) {
        return isAdmin() || (requestingUserId != null && requestingUserId.equals(ownerId));
    }

    public void requireAccess(Long ownerId, Long requestingUserId, String message) {
        if (!canAccess(ownerId, requestingUserId)) {
            throw new ForbiddenException(message);
        }
    }

    public void requireAdmin(String action) {
        if (!isAdmin()) {
            throw new ForbiddenException("Apenas administradores podem " + action + ".");
        }
    }
}
