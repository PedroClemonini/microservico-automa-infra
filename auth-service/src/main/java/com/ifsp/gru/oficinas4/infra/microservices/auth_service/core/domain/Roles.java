package com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain;

/** Papéis do sistema. Vão no claim "role" do JWT; o app-service autoriza só por ele. */
public final class Roles {
    public static final String ADMIN = "ADMIN";
    public static final String USER = "USER";

    /** Nome do claim do JWT com o papel. */
    public static final String CLAIM = "role";

    private Roles() {
    }
}
