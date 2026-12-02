package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.quota.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record QuotaRequest(
        @NotNull(message = "Informe a cota de CPU") @Min(value = 0, message = "A cota de CPU não pode ser negativa")
        @Max(value = 1024, message = "A cota de CPU pode ser no máximo 1024 vCPUs") Integer cpuCores,
        @NotNull(message = "Informe a cota de memória") @Min(value = 0, message = "A cota de memória não pode ser negativa")
        @Max(value = 4194304, message = "A cota de memória pode ser no máximo 4 TB") Integer memoryMb,
        @NotNull(message = "Informe a cota de disco") @Min(value = 0, message = "A cota de disco não pode ser negativa")
        @Max(value = 100000, message = "A cota de disco pode ser no máximo 100000 GB") Integer diskGb) {
}
