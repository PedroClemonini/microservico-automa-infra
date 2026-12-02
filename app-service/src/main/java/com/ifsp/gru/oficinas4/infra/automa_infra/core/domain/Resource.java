package com.ifsp.gru.oficinas4.infra.automa_infra.core.domain;
import com.ifsp.gru.oficinas4.infra.automa_infra.Configuration.StringListConverter;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Resource {

    private Long id;

    private ResourceType resourceType;

    private String name;

    private String description;

    private String version;

    public static final String KIND_SCRIPT = "SCRIPT";
    public static final String KIND_ANSIBLE = "ANSIBLE";

    /** SCRIPT = comandos shell (codeSnippet); ANSIBLE = tarefas Ansible em YAML (ansibleTasks). Nulo = SCRIPT. */
    private String kind;

    private List<String> codeSnippet;

    /** Lista de tarefas Ansible (YAML), validada pelo ansible-service ao salvar. */
    private String ansibleTasks;

    private Boolean active = true;

    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt;

    private Long createdById;
    private String createdByName;
    private String createdByEmail;

    public String effectiveKind() {
        return KIND_ANSIBLE.equalsIgnoreCase(kind) ? KIND_ANSIBLE : KIND_SCRIPT;
    }

    /** Tem algo para rodar na VM? */
    public boolean hasWork() {
        if (KIND_ANSIBLE.equals(effectiveKind())) return ansibleTasks != null && !ansibleTasks.isBlank();
        return codeSnippet != null && codeSnippet.stream().anyMatch(c -> c != null && !c.isBlank());
    }



}
