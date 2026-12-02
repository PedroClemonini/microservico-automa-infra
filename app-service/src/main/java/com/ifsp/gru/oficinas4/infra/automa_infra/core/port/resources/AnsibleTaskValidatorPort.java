package com.ifsp.gru.oficinas4.infra.automa_infra.core.port.resources;

import java.util.List;

/** Valida as tarefas Ansible de um recurso com as mesmas regras de quem vai executá-las. */
public interface AnsibleTaskValidatorPort {

    /** @return erros encontrados (vazio = válido) */
    List<String> validate(String tasksYaml);
}
