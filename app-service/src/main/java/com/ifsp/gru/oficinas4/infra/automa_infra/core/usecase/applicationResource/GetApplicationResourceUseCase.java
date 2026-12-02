package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.applicationResource;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationResource;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.applicationResources.ApplicationResourceRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ResourceNotFoundException;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ForbiddenException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GetApplicationResourceUseCase {

    private final ApplicationResourceRepositoryPort repository;
    private final AccessPolicy accessPolicy;

    @Transactional(readOnly = true)
    public ApplicationResource execute(Long id, Long requestingUserId) {

        ApplicationResource appResource = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vínculo não encontrado com ID: " + id));

        Long appOwnerId = appResource.getApplication().getCreatedById();

        if (!accessPolicy.canAccess(appOwnerId, requestingUserId)) {
            throw new ForbiddenException("Você não tem permissão para visualizar este recurso.");
        }

        return appResource;
    }
}