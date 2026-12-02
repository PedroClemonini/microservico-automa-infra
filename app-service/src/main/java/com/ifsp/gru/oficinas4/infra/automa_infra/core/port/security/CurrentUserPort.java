package com.ifsp.gru.oficinas4.infra.automa_infra.core.port.security;

/** Quem está fazendo a requisição atual (lido do JWT já validado). */
public interface CurrentUserPort {

    /** true se o token traz o claim role=ADMIN. */
    boolean isAdmin();
}
