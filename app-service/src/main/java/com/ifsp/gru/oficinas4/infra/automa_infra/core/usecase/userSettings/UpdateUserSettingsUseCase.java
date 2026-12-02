package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.userSettings;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.SshPublicKeys;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.UserSettings;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.userSettings.UserSettingsRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class UpdateUserSettingsUseCase {

    private final UserSettingsRepositoryPort repository;

    /** Texto vazio remove as chaves padrão. Mesma validação das chaves da aplicação (rejeita chave privada). */
    @Transactional
    public UserSettings execute(Long userId, String defaultSshPublicKeys) {
        UserSettings settings = repository.findByUserId(userId).orElseGet(() -> UserSettings.builder().userId(userId).build());
        settings.setDefaultSshPublicKeys(SshPublicKeys.normalize(defaultSshPublicKeys));
        settings.setUpdatedAt(LocalDateTime.now());
        return repository.save(settings);
    }
}
