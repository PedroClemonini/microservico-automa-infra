package com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.usecases;


import com.ifsp.gru.oficinas4.infra.microservices.auth_service.exception.BusinessException;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.Roles;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.User;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.infraestructure.bootstrap.AdminProperties;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.port.UserRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class RegisterUserUseCase {

    private final UserRepositoryPort userRepository;
    private final PasswordEncoder passwordEncoder; // Injeção do componente de segurança
    private final AdminProperties adminProperties;

    @Transactional
    public User execute(User newUser) {
        // 1. Regra de Negócio: Verificar unicidade do e-mail
        // O e-mail da conta administradora é reservado: ela só é criada na inicialização
        if (adminProperties.isReserved(newUser.getEmail()) || userRepository.existsByEmail(newUser.getEmail())) {
            throw new BusinessException("O e-mail " + newUser.getEmail() + " já está em uso.");
        }

        // 2. Regra de Segurança: Criptografar a senha
        String encryptedPassword = passwordEncoder.encode(newUser.getPassword());
        newUser.setPassword(encryptedPassword);

        // 3. Regra de Segurança: o papel nunca vem do cliente; todo cadastro público é USER
        newUser.setRole(Roles.USER);

        // 4. Persistência
        return userRepository.save(newUser);
    }
}