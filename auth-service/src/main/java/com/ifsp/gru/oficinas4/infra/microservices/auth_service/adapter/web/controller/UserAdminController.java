package com.ifsp.gru.oficinas4.infra.microservices.auth_service.adapter.web.controller;

import com.ifsp.gru.oficinas4.infra.microservices.auth_service.adapter.web.dto.UserCreateRequest;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.adapter.web.dto.UserResponse;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.adapter.web.dto.UserUpdateRequest;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.adapter.web.mapper.UserWebMapper;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.User;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.port.UserRepositoryPort;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.usecases.CreateUserUseCase;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.usecases.UpdateUserUseCase;
import com.ifsp.gru.oficinas4.infra.microservices.auth_service.infraestructure.security.AuthTokenIssuer;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;

/**
 * Gestão de contas pelo administrador (acesso: ROLE_ADMIN no SecurityConfig).
 *   GET  /api/users       lista (sem senha)
 *   POST /api/users       cria a conta com senha inicial (não há cadastro público)
 *   PUT  /api/users/{id}  altera nome, e-mail, perfil e, se enviada, a senha
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserAdminController {

    private final UserRepositoryPort userRepository;
    private final UserWebMapper mapper;
    private final CreateUserUseCase createUser;
    private final UpdateUserUseCase updateUser;
    private final AuthTokenIssuer tokenIssuer;

    @GetMapping
    public ResponseEntity<List<UserResponse>> list() {
        return ResponseEntity.ok(userRepository.findAll().stream()
                .sorted(Comparator.comparing(User::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(mapper::toResponse)
                .toList());
    }

    @PostMapping
    public ResponseEntity<UserResponse> create(@RequestBody @Valid UserCreateRequest request) {
        User created = createUser.execute(request.getName(), request.getEmail(), request.getPassword(), request.getRole());
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(created));
    }

    /**
     * Na própria conta devolve também um token novo: o JWT leva o e-mail (subject) e o nome,
     * e o token antigo deixaria de valer no auth-service se o e-mail mudasse.
     */
    @PutMapping("/{id}")
    public ResponseEntity<AuthResponse> update(@AuthenticationPrincipal User actor, @PathVariable Long id,
                                               @RequestBody @Valid UserUpdateRequest request) {
        User updated = updateUser.execute(actor.getId(), id, request.getName(), request.getEmail(),
                request.getRole(), request.getPassword());
        return ResponseEntity.ok(AuthResponse.builder()
                .token(updated.getId().equals(actor.getId()) ? tokenIssuer.issue(updated) : null)
                .user(mapper.toResponse(updated))
                .build());
    }
}
