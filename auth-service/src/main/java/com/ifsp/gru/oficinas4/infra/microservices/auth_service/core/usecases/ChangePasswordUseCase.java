package com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.usecases;

import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.User;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.port.UserRepositoryPort;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.exception.BusinessException;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Qualquer usuário troca a própria senha, confirmando a atual. */
@Component
@RequiredArgsConstructor
public class ChangePasswordUseCase {

    private final UserRepositoryPort userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public void execute(Long userId, String currentPassword, String newPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));
        // 400 e não 401: o front encerra a sessão em qualquer 401
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new BusinessException("A senha atual está incorreta.");
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new BusinessException("A nova senha precisa ser diferente da atual.");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }
}
