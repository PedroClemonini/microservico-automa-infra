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
@Table(name = "user_quotas")
@Getter
@Setter
@NoArgsConstructor
public class ResourceQuotaJpaEntity {

    /** Id do usuário no auth-service (claim "id" do JWT). */
    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "cpu_cores", nullable = false)
    private int cpuCores;

    @Column(name = "memory_mb", nullable = false)
    private int memoryMb;

    @Column(name = "disk_gb", nullable = false)
    private int diskGb;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
