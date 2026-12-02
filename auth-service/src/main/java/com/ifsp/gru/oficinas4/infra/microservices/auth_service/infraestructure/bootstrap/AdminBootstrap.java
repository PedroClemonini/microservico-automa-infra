package com.ifsp.gru.oficinas4.infra.microservices.auth_service.infraestructure.bootstrap;

import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.Roles;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.User;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.port.UserRepositoryPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Garante a conta administradora na inicialização.
 * - Não existe: cria com ADMIN_PASSWORD (se não houver senha configurada, só avisa no log).
 * - Já existe: garante o papel ADMIN; a senha NÃO é alterada (troque pelo banco se precisar).
 * Nenhuma outra conta pode usar esse e-mail (UserRules), então a conta só nasce por aqui.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {

    private static final int MIN_PASSWORD = 8;

    private final AdminProperties admin;
    private final UserRepositoryPort userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (admin.getEmail() == null || admin.getEmail().isBlank()) {
            log.warn("ADMIN_EMAIL não configurado: nenhuma conta administradora será garantida.");
            return;
        }
        String email = admin.getEmail().trim().toLowerCase();

        Optional<User> existing = userRepository.findByEmail(email);
        if (existing.isPresent()) {
            User user = existing.get();
            if (!Roles.ADMIN.equals(user.getRole())) {
                user.setRole(Roles.ADMIN);
                userRepository.save(user);
                log.info("Conta {} promovida a ADMIN.", email);
            }
            return;
        }

        String password = admin.getPassword();
        if (password == null || password.length() < MIN_PASSWORD) {
            log.warn("Conta administradora {} não existe e ADMIN_PASSWORD não está configurada (mínimo {} caracteres): não foi criada.",
                    email, MIN_PASSWORD);
            return;
        }

        User user = new User();
        user.setName(admin.getName());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(password));
        user.setRole(Roles.ADMIN);
        userRepository.save(user);
        log.info("Conta administradora {} criada.", email);
    }
}
