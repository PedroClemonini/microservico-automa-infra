package com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.usecases;

import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.User;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.port.UserRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Administrador cria a conta e repassa a senha inicial ao usuário (não há cadastro público). */
@Component
@RequiredArgsConstructor
public class CreateUserUseCase {

    private final UserRepositoryPort userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserRules rules;

    @Transactional
    public User execute(String name, String email, String rawPassword, String role) {
        String normalized = UserRules.normalizeEmail(email);
        rules.checkEmailAvailable(normalized, null);

        User user = new User();
        user.setName(name.trim());
        user.setEmail(normalized);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRole(UserRules.role(role));
        return userRepository.save(user);
    }
}
