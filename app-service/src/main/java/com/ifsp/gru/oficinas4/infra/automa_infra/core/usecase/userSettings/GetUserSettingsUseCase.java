package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.userSettings;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.UserSettings;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.userSettings.UserSettingsRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Configurações do próprio usuário (sempre do usuário do token: não há como ler as de outro). */
@Service
@RequiredArgsConstructor
public class GetUserSettingsUseCase {

    private final UserSettingsRepositoryPort repository;

    @Transactional(readOnly = true)
    public UserSettings execute(Long userId) {
        return repository.findByUserId(userId).orElseGet(() -> UserSettings.builder().userId(userId).build());
    }
}
