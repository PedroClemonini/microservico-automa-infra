package com.ifsp.gru.oficinas4.infra.automa_infra.exception;

/**
 * Usuário autenticado, mas sem permissão sobre o recurso (HTTP 403).
 * Diferente de {@link UnauthorizedException} (HTTP 401), que indica sessão ausente/inválida
 * e faz o front-end deslogar o usuário.
 */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
