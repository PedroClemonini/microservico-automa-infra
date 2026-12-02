package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.quota.dto;

import java.util.List;

public record QuotaOverviewResponse(SizeDto defaults, List<UserQuotaDto> users) {

    public record UserQuotaDto(Long userId, String ownerName, String ownerEmail, SizeDto limit, boolean custom,
                               SizeDto used, int applications) {
    }
}
