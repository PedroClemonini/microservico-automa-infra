package com.ifsp.gru.oficinas4.infra.microservices.auth_service.infraestructure.bootstrap;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Conta administradora criada na inicialização (app.admin.email / app.admin.password).
 * O e-mail só serve para criar a conta: a autorização usa o papel gravado no banco e emitido no JWT.
 */
@Component
@ConfigurationProperties(prefix = "app.admin")
@Getter
@Setter
public class AdminProperties {
    private String email;
    private String password;
    private String name = "Administrador";

    public boolean isReserved(String candidate) {
        return email != null && !email.isBlank() && candidate != null && email.trim().equalsIgnoreCase(candidate.trim());
    }
}
