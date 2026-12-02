package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.infrastructure.security;

import com.ifsp.gru.oficinas4.infra.automa_infra.Configuration.JwtAuthenticationFilter;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.security.CurrentUserPort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Lê o papel das authorities montadas pelo {@link JwtAuthenticationFilter} a partir do claim "role". */
@Component
public class SecurityContextCurrentUser implements CurrentUserPort {

    @Override
    public boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() && auth.getAuthorities().stream()
                .anyMatch(a -> JwtAuthenticationFilter.ROLE_ADMIN.equals(a.getAuthority()));
    }
}
