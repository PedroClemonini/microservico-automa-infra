package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.resource;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Resource;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.resources.AnsibleTaskValidatorPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** Recurso do tipo ANSIBLE: as tarefas precisam passar pela validação do ansible-service antes de salvar. */
@Component
@RequiredArgsConstructor
public class AnsibleTaskRules {

    private final AnsibleTaskValidatorPort validator;

    public void check(Resource resource) {
        if (!Resource.KIND_ANSIBLE.equals(resource.effectiveKind())) return;
        String tasks = resource.getAnsibleTasks();
        if (tasks == null || tasks.isBlank()) {
            throw new BusinessException("Escreva as tarefas Ansible do recurso.");
        }
        List<String> errors = validator.validate(tasks);
        if (!errors.isEmpty()) {
            throw new BusinessException("Tarefas Ansible inválidas: " + String.join(" | ", errors));
        }
    }
}
