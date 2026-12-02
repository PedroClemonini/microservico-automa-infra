package com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.usecases;

import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.Roles;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.User;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.port.UserRepositoryPort;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.exception.BusinessException;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.infraestructure.bootstrap.AdminProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Locale;

/** Regras comuns de cadastro e edição de contas (feitas só por administradores). */
@Component
@RequiredArgsConstructor
class UserRules {

    private final UserRepositoryPort userRepository;
    private final AdminProperties adminProperties;

    static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    static String role(String requested) {
        if (requested == null || requested.isBlank()) {
            return Roles.USER;
        }
        String role = requested.trim().toUpperCase(Locale.ROOT);
        if (!Roles.ADMIN.equals(role) && !Roles.USER.equals(role)) {
            throw new BusinessException("Perfil inválido: use ADMIN ou USER.");
        }
        return role;
    }

    /** O e-mail não pode ser de outra conta nem o da conta administradora inicial (ADMIN_EMAIL). */
    void checkEmailAvailable(String email, Long ownerId) {
        userRepository.findByEmailIgnoreCase(email).ifPresent(other -> {
            if (!other.getId().equals(ownerId)) {
                throw new BusinessException("O e-mail " + email + " já está em uso.");
            }
        });
        if (adminProperties.isReserved(email)) {
            throw new BusinessException("O e-mail " + email + " é reservado para a conta administradora inicial.");
        }
    }

    /** Conta criada pelo AdminBootstrap: na próxima inicialização ela voltaria (ou outra seria criada). */
    boolean isBootstrapAccount(User user) {
        return adminProperties.isReserved(user.getEmail());
    }
}
