package com.ifsp.gru.oficinas4.infra.automa_infra.core.port.userSettings;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.UserSettings;

import java.util.Optional;

public interface UserSettingsRepositoryPort {
    Optional<UserSettings> findByUserId(Long userId);

    UserSettings save(UserSettings settings);
}
