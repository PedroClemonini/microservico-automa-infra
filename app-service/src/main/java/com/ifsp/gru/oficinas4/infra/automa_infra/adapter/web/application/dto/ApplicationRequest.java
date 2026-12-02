package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Dados que o cliente pode enviar para criar/editar uma aplicação.
 * Status e IP NÃO fazem parte do contrato: são controlados apenas pelo fluxo de deploy.
 */
@Data
@NoArgsConstructor
public class ApplicationRequest {

    @NotBlank(message = "O nome é obrigatório")
    @Size(max = 255, message = "O nome deve ter no máximo 255 caracteres")
    private String name;

    @Size(max = 1000, message = "A descrição deve ter no máximo 1000 caracteres")
    private String description;

    // Nome de usuário Linux válido (vai para o cloud-init da VM)
    @Pattern(regexp = "^[a-z_][a-z0-9_-]{0,31}$",
            message = "Usuário SSH inválido: use letras minúsculas, números, '_' ou '-' (máx. 32), começando por letra ou '_'")
    private String sshUser;

    // Sem quebras de linha/caracteres de controle (evita injeção no chpasswd do cloud-init)
    @Size(min = 8, max = 128, message = "A senha SSH deve ter entre 8 e 128 caracteres")
    @Pattern(regexp = "^[^\\p{Cntrl}]*$", message = "A senha SSH não pode conter quebras de linha ou caracteres de controle")
    private String sshPassword;
}
