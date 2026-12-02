package com.ifsp.gru.oficinas4.infra.microservices.auth_service.adapter.web.controller;

import com.ifsp.gru.oficinas4.infra.microservices.auth_service.adapter.web.dto.UserLoginRequest;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.adapter.web.mapper.UserWebMapper;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.User;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.usecases.FindUserByEmailUseCase;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.infraestructure.security.AuthTokenIssuer;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Só login: não há cadastro público, as contas são criadas por um administrador (UserAdminController). */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserWebMapper mapper;
    private final AuthTokenIssuer tokenIssuer;
    private final AuthenticationManager authenticationManager;
    private final FindUserByEmailUseCase findUserByEmailUseCase;

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody @Valid UserLoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));

        // Papel lido do banco a cada login: é o que o app-service usa para autorizar
        User user = findUserByEmailUseCase.execute(request.getEmail());
        return ResponseEntity.ok(AuthResponse.builder()
                .token(tokenIssuer.issue(user))
                .user(mapper.toResponse(user))
                .build());
    }
}
