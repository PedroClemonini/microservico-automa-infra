package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "user_settings")
@Getter
@Setter
@NoArgsConstructor
public class UserSettingsJpaEntity {

    /** Id do usuário no auth-service (claim "id" do JWT). */
    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "default_ssh_public_keys", columnDefinition = "TEXT")
    private String defaultSshPublicKeys;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
