package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.resource;




import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Resource;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.resources.ResourceRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ResourceNotFoundException;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ForbiddenException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class ToggleResourceActiveUseCase {

    private final ResourceRepositoryPort resourceRepository;
    private final AccessPolicy accessPolicy;

    @Transactional

    public Resource execute(Long id, Long requestingUserId) {


        Resource resource = resourceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recurso não encontrado: " + id));

        accessPolicy.requireAdmin("ativar ou desativar recursos");


        boolean currentStatus = Boolean.TRUE.equals(resource.getActive());
        resource.setActive(!currentStatus);

        resource.setUpdatedAt(LocalDateTime.now());

        return resourceRepository.save(resource);
    }
}