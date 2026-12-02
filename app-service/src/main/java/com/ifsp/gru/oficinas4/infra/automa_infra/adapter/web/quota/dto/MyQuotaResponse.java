package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.quota.dto;

/** Cota do usuário logado. Administradores: {@code unlimited = true} e {@code limit} nulo. */
public record MyQuotaResponse(boolean unlimited, SizeDto limit, SizeDto used, boolean custom) {
}
