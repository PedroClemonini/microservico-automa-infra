package com.ifsp.gru.oficinas4.infra.automa_infra.core.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Cota de recursos de um usuário definida por um administrador (soma de todas as aplicações dele). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResourceQuota {
    private Long userId;
    private int cpuCores;
    private int memoryMb;
    private int diskGb;
    private LocalDateTime updatedAt;

    public VmSize limit() {
        return new VmSize(cpuCores, memoryMb, diskGb);
    }
}
