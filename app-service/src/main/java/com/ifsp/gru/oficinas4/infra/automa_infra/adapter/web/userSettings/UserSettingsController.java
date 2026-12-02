package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.userSettings;

import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.userSettings.dto.UserSettingsRequest;
import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.userSettings.dto.UserSettingsResponse;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.userSettings.GetUserSettingsUseCase;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.userSettings.UpdateUserSettingsUseCase;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.UnauthorizedException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Configurações do usuário logado ("me" = id do token; não recebe id na URL). */
@RestController
@RequestMapping("/api/me/settings")
@RequiredArgsConstructor
public class UserSettingsController {

    private final GetUserSettingsUseCase getUseCase;
    private final UpdateUserSettingsUseCase updateUseCase;

    @GetMapping
    public ResponseEntity<UserSettingsResponse> get(Authentication authentication) {
        return ResponseEntity.ok(UserSettingsResponse.from(getUseCase.execute(userId(authentication))));
    }

    @PutMapping
    public ResponseEntity<UserSettingsResponse> update(@RequestBody @Valid UserSettingsRequest request, Authentication authentication) {
        return ResponseEntity.ok(UserSettingsResponse.from(updateUseCase.execute(userId(authentication), request.defaultSshPublicKeys())));
    }

    private static Long userId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Long userId)) {
            throw new UnauthorizedException("Usuário não autenticado.");
        }
        return userId;
    }
}
