package com.ifsp.gru.oficinas4.infra.automa_infra.core.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Preferências de cada usuário (uma linha por usuário, criada no primeiro salvamento). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSettings {
    private Long userId;
    /** Chaves SSH públicas usadas por padrão em novas aplicações, uma por linha (ver {@link SshPublicKeys}). */
    private String defaultSshPublicKeys;
    private LocalDateTime updatedAt;
}
