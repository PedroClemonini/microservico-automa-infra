package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.resource;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Resource;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.resources.ResourceRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ListResourcesUseCase {

    private final ResourceRepositoryPort resourceRepository;
    private final AccessPolicy accessPolicy;

    @Transactional(readOnly = true)

    public Page<Resource> execute(String name, Long typeId, Boolean active, Pageable pageable, Long requestingUserId) {
        // Catálogo compartilhado: o administrador vê tudo; usuários só os recursos ativos (os que podem vincular)
        Boolean effectiveActive = accessPolicy.isAdmin() ? active : Boolean.TRUE;
        return resourceRepository.search(name, typeId, effectiveActive, pageable);
    }
}