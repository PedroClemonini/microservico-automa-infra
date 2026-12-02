package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.resourceType;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ResourceType;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.resourceTypes.ResourceTypeRepositoryPort;

import com.ifsp.gru.oficinas4.infra.automa_infra.exception.DuplicateResourceException;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ResourceNotFoundException;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ForbiddenException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class UpdateResourceTypeUseCase {

    private final ResourceTypeRepositoryPort repository;

    @Transactional
    public ResourceType execute(Long id, ResourceType incomingData, Long requestingUserId) {

        ResourceType existing = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tipo de Recurso não encontrado: " + id));


        if (!requestingUserId.equals(existing.getCreatedById())) {
            throw new ForbiddenException("Permissão negada. Você não é o dono deste Tipo de Recurso.");
        }

        if (incomingData.getName() != null && !incomingData.getName().isBlank()) {

            if (!incomingData.getName().equalsIgnoreCase(existing.getName()) &&
                    repository.existsByNameIgnoreCaseAndCreatedById(incomingData.getName(), requestingUserId)) {
                throw new DuplicateResourceException("Já existe outro Tipo com este nome.");
            }
            existing.setName(incomingData.getName());
        }

        if (incomingData.getDescription() != null) {
            existing.setDescription(incomingData.getDescription());
        }

        existing.setUpdatedAt(LocalDateTime.now());

        return repository.save(existing);
    }
}
