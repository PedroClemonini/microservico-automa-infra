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
public class CreateApplicationUseCase {

    private final ApplicationRepositoryPort applicationRepositoryPort;

    @Transactional
    public Application execute(Application application, Long userId, String userName, String userEmail) {
        if (isBlank(application.getSshUser()) || isBlank(application.getSshPassword())) {
            throw new BusinessException("Usuário e senha SSH são obrigatórios para criar uma aplicação.");
        }

        application.setCreatedById(userId);
        application.setCreatedByName(userName);
        application.setCreatedByEmail(userEmail);

        LocalDateTime now = LocalDateTime.now();
        application.setCreatedAt(now);
        application.setUpdatedAt(now);

        // Status e IP são sempre definidos pelo sistema, nunca pelo cliente
        application.setStatus(ApplicationStatus.DRAFT);
        application.setIpAddress(null);
        application.setLastDeployedAt(null);

        return applicationRepositoryPort.save(application);
    }

    private boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
