package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.resource.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class ResourceRequest {

    @NotNull(message = "O ID do tipo de recurso é obrigatório")
    private Long resourceTypeId;

    @NotBlank(message = "O nome é obrigatório")
    @Size(max = 255)
    private String name;

    private String description;

    @Size(max = 50)
    private String version;

    private List<String> codeSnippet;

    /** SCRIPT (padrão, usa codeSnippet) ou ANSIBLE (usa ansibleTasks). */
    @jakarta.validation.constraints.Pattern(regexp = "(?i)SCRIPT|ANSIBLE", message = "Tipo deve ser SCRIPT ou ANSIBLE")
    private String kind;

    @Size(max = 65536, message = "Tarefas Ansible com no máximo 64 KB")
    private String ansibleTasks;

    private Boolean active;
}