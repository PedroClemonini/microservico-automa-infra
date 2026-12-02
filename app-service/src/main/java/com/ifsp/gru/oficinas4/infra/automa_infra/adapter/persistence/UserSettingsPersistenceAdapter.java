package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence;

import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.entity.UserSettingsJpaEntity;
import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.repository.UserSettingsRepository;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.UserSettings;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.userSettings.UserSettingsRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class UserSettingsPersistenceAdapter implements UserSettingsRepositoryPort {

    private final UserSettingsRepository repository;

    @Override
    public Optional<UserSettings> findByUserId(Long userId) {
        return repository.findById(userId).map(e -> new UserSettings(e.getUserId(), e.getDefaultSshPublicKeys(), e.getUpdatedAt()));
    }

    @Override
    public UserSettings save(UserSettings settings) {
        UserSettingsJpaEntity entity = repository.findById(settings.getUserId()).orElseGet(UserSettingsJpaEntity::new);
        entity.setUserId(settings.getUserId());
        entity.setDefaultSshPublicKeys(settings.getDefaultSshPublicKeys());
        entity.setUpdatedAt(settings.getUpdatedAt());
        UserSettingsJpaEntity saved = repository.save(entity);
        return new UserSettings(saved.getUserId(), saved.getDefaultSshPublicKeys(), saved.getUpdatedAt());
    }
}
