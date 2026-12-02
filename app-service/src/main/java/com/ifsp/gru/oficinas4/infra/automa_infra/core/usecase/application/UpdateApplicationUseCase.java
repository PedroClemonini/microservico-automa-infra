package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationStatus;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class UpdateApplicationUseCase {

    private final ApplicationRepositoryPort applicationRepository;

    @Transactional
    public Application execute(Long id, Application incomingData, Long requestingUserId) {
        Application existingApp = ApplicationAccess.findOwned(applicationRepository, id, requestingUserId, "editar");

        if (ApplicationStatus.isBusy(existingApp.getStatus())) {
            throw new BusinessException("Aguarde a operação em andamento terminar antes de editar a aplicação.");
        }

        if (hasText(incomingData.getName())) {
            existingApp.setName(incomingData.getName());
        }
        if (incomingData.getDescription() != null) {
            existingApp.setDescription(incomingData.getDescription());
        }
        if (hasText(incomingData.getSshUser())) {
            existingApp.setSshUser(incomingData.getSshUser());
        }
        if (hasText(incomingData.getSshPassword())) {
            existingApp.setSshPassword(incomingData.getSshPassword());
        }
        // Status e IP não são editáveis: mudam apenas pelo fluxo de deploy/destroy.

        existingApp.setUpdatedAt(LocalDateTime.now());
        return applicationRepository.save(existingApp);
    }

    private boolean hasText(String text) {
        return text != null && !text.isBlank();
    }
}
