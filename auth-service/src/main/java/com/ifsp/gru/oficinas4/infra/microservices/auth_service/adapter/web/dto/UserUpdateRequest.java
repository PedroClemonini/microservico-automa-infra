package com.ifsp.gru.oficinas4.infra.microservices.auth_service.adapter.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserUpdateRequest {

    @NotBlank(message = "O nome é obrigatório")
    @Size(max = 120, message = "O nome pode ter até 120 caracteres")
    private String name;

    @NotBlank(message = "O e-mail é obrigatório")
    @Email(message = "Formato de e-mail inválido")
    @Size(max = 254, message = "E-mail longo demais")
    private String email;

    @NotBlank(message = "O perfil é obrigatório")
    @Pattern(regexp = "ADMIN|USER", message = "Perfil inválido")
    private String role;

    /** Nova senha; ausente = mantém a atual */
    @Size(min = 8, max = 128, message = "A senha deve ter entre 8 e 128 caracteres")
    private String password;
}
