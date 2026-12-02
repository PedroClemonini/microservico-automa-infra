package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.userSettings.dto;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.UserSettings;

import java.time.LocalDateTime;

public record UserSettingsResponse(String defaultSshPublicKeys, LocalDateTime updatedAt) {
    public static UserSettingsResponse from(UserSettings s) {
        return new UserSettingsResponse(s.getDefaultSshPublicKeys(), s.getUpdatedAt());
    }
}
