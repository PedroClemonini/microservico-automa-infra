package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.userSettings.dto;

import jakarta.validation.constraints.Size;

/** Chaves SSH públicas padrão, uma por linha. Vazio/nulo remove. */
public record UserSettingsRequest(
        @Size(max = 20000, message = "Texto muito longo (máximo 20.000 caracteres)")
        String defaultSshPublicKeys
) {}
