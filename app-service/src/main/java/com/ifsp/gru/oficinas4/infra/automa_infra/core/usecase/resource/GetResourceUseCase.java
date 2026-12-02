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

@Service
@RequiredArgsConstructor
public class GetResourceUseCase {

    private final ResourceRepositoryPort resourceRepository;
    private final AccessPolicy accessPolicy;

    @Transactional(readOnly = true)

    public Resource execute(Long id, Long requestingUserId) {


        Resource resource = resourceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recurso não encontrado: " + id));

        // Catálogo compartilhado: qualquer usuário consulta; recurso inativo só o administrador vê
        if (Boolean.FALSE.equals(resource.getActive()) && !accessPolicy.isAdmin()) {
            throw new ResourceNotFoundException("Recurso não encontrado: " + id);
        }

        return resource;
    }
}