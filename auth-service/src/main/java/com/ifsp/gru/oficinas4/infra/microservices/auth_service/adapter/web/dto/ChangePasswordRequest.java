package com.ifsp.gru.oficinas4.infra.microservices.auth_service.adapter.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ChangePasswordRequest {

    @NotBlank(message = "Informe a senha atual")
    private String currentPassword;

    @NotBlank(message = "Informe a nova senha")
    @Size(min = 8, max = 128, message = "A senha deve ter entre 8 e 128 caracteres")
    private String newPassword;
}
