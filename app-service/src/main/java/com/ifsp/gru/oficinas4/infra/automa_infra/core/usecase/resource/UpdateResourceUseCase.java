package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.resource;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Resource;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ResourceType;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.applicationResources.ApplicationResourceRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.resources.ResourceRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.resourceTypes.ResourceTypeRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ResourceNotFoundException;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ForbiddenException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
@Service
@RequiredArgsConstructor
public class UpdateResourceUseCase {

    private final ResourceRepositoryPort resourceRepository;
    private final AccessPolicy accessPolicy;
    private final ResourceTypeRepositoryPort resourceTypeRepository;
    private final ApplicationResourceRepositoryPort applicationResourceRepository;
    private final AnsibleTaskRules ansibleTaskRules;

    @Transactional

    public Resource execute(Long id, Resource incomingData, Long requestingUserId) {


        Resource existingResource = resourceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recurso não encontrado com ID: " + id));


        accessPolicy.requireAdmin("editar recursos");

        if (incomingData.getResourceType() != null && incomingData.getResourceType().getId() != null) {
            Long newTypeId = incomingData.getResourceType().getId();


            if (!newTypeId.equals(existingResource.getResourceType().getId())) {
                ResourceType newResourceType = resourceTypeRepository.findById(newTypeId)
                        .orElseThrow(() -> new ResourceNotFoundException("Tipo de recurso não encontrado com ID: " + newTypeId));
                existingResource.setResourceType(newResourceType);
            }
        }

        if (hasText(incomingData.getName())) {
            existingResource.setName(incomingData.getName());
        }

        if (hasText(incomingData.getDescription())) {
            existingResource.setDescription(incomingData.getDescription());
        }

        if (hasText(incomingData.getVersion())) {
            existingResource.setVersion(incomingData.getVersion());
        }

        boolean commandsChanged = false;
        if (incomingData.getCodeSnippet() != null) {
            commandsChanged = !incomingData.getCodeSnippet().equals(existingResource.getCodeSnippet());
            existingResource.setCodeSnippet(incomingData.getCodeSnippet());
        }
        if (incomingData.getKind() != null) {
            String kind = Resource.KIND_ANSIBLE.equalsIgnoreCase(incomingData.getKind()) ? Resource.KIND_ANSIBLE : Resource.KIND_SCRIPT;
            commandsChanged |= !kind.equals(existingResource.effectiveKind());
            existingResource.setKind(kind);
        }
        if (incomingData.getAnsibleTasks() != null) {
            commandsChanged |= !incomingData.getAnsibleTasks().equals(existingResource.getAnsibleTasks());
            existingResource.setAnsibleTasks(incomingData.getAnsibleTasks());
        }
        if (Resource.KIND_SCRIPT.equals(existingResource.effectiveKind())) {
            existingResource.setAnsibleTasks(null);
        }
        ansibleTaskRules.check(existingResource);

        if (incomingData.getActive() != null) {
            existingResource.setActive(incomingData.getActive());
        }


        existingResource.setUpdatedAt(LocalDateTime.now());

        Resource saved = resourceRepository.save(existingResource);
        if (commandsChanged) {
            // Comandos novos ainda não rodaram nas VMs: volta a pendente para o próximo "Aplicar configuração"/deploy
            applicationResourceRepository.markPendingByResourceId(saved.getId());
        }
        return saved;
    }

    private boolean hasText(String text) {
        return text != null && !text.isBlank();
    }
}