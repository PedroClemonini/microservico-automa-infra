package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.application.dto;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.OperatingSystem;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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

    // Chaves SSH públicas (uma por linha). O formato de cada linha é validado em SshPublicKeys.
    // Na edição: null = manter as atuais; texto vazio = remover todas.
    @Size(max = 20000, message = "As chaves SSH devem ter no máximo 20000 caracteres")
    private String sshPublicKeys;

    // Hostname da VM (rótulo DNS, validado em Hostnames). Na criação, ausente/vazio = nome da VM;
    // na edição, null = manter e texto vazio = voltar ao nome da VM.
    @Size(max = 63, message = "O hostname deve ter no máximo 63 caracteres")
    private String hostname;

    // UBUNTU ou DEBIAN. Na criação, ausente = DEBIAN; na edição, ausente = manter.
    private OperatingSystem operatingSystem;

    // Recursos da VM. Na criação, ausente = padrão (VmSize.DEFAULT); na edição, ausente = manter.
    // Faixas conferidas em VmSize.validatedForVm(); a cota do usuário, no ResourceQuotaService.
    @Min(value = 1, message = "A VM deve ter ao menos 1 vCPU")
    @Max(value = 16, message = "A VM pode ter no máximo 16 vCPUs")
    private Integer cpuCores;

    @Min(value = 512, message = "A VM deve ter ao menos 512 MB de memória")
    @Max(value = 65536, message = "A VM pode ter no máximo 64 GB de memória")
    private Integer memoryMb;

    @Min(value = 20, message = "O disco deve ter ao menos 20 GB (tamanho do template)")
    @Max(value = 1000, message = "O disco pode ter no máximo 1000 GB")
    private Integer diskGb;
}
