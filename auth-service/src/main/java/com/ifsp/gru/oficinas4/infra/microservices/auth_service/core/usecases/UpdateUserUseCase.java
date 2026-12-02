package com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.usecases;

import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.Roles;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.User;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.port.UserRepositoryPort;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.exception.BusinessException;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrador altera nome, e-mail, perfil e (opcionalmente) a senha de qualquer conta, inclusive a própria.
 * Não deixa o administrador tirar o próprio acesso nem mexer no e-mail/perfil da conta administradora inicial.
 */
@Component
@RequiredArgsConstructor
public class UpdateUserUseCase {

    private final UserRepositoryPort userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserRules rules;

    @Transactional
    public User execute(Long actorId, Long userId, String name, String email, String role, String newPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário " + userId + " não encontrado."));

        String normalized = UserRules.normalizeEmail(email);
        String newRole = UserRules.role(role);
        boolean emailChanged = !normalized.equalsIgnoreCase(user.getEmail());

        if (rules.isBootstrapAccount(user) && (emailChanged || !Roles.ADMIN.equals(newRole))) {
            throw new BusinessException("O e-mail e o perfil da conta administradora inicial (ADMIN_EMAIL) não podem ser alterados.");
        }
        if (user.getId().equals(actorId) && !Roles.ADMIN.equals(newRole)) {
            throw new BusinessException("Você não pode remover o seu próprio acesso de administrador.");
        }
        if (emailChanged) {
            rules.checkEmailAvailable(normalized, user.getId());
            user.setEmail(normalized);
        }

        user.setName(name.trim());
        user.setRole(newRole);
        if (newPassword != null && !newPassword.isEmpty()) {
            user.setPassword(passwordEncoder.encode(newPassword));
        }
        return userRepository.save(user);
    }
}
