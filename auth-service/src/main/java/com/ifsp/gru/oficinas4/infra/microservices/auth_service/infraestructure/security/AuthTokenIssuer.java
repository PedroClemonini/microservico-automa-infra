package com.ifsp.gru.oficinas4.infra.microservices.auth_service.infraestructure.security;

import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.Roles;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/** Emite o JWT de um usuário: subject = e-mail; claims id, name e role (o app-service autoriza por eles). */
@Component
@RequiredArgsConstructor
public class AuthTokenIssuer {

    private final JwtService jwtService;

    public String issue(User user) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("id", user.getId());
        claims.put("name", user.getName());
        claims.put(Roles.CLAIM, user.getRole());
        return jwtService.generateToken(claims, user);
    }
}
