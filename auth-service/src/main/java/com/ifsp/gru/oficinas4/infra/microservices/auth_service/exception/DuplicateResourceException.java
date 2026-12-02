package com.ifsp.gru.oficinas4.infra.microservices.auth_service.exception;

public class DuplicateResourceException extends RuntimeException {
    public DuplicateResourceException(String message) {
        super(message);
    }
}
