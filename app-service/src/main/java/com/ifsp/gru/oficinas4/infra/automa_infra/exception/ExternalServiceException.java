package com.ifsp.gru.oficinas4.infra.automa_infra.exception;

/** Serviço externo (ex.: API do Proxmox) indisponível ou com resposta inesperada: vira 502. */
public class ExternalServiceException extends RuntimeException {
    public ExternalServiceException(String message) {
        super(message);
    }

    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
