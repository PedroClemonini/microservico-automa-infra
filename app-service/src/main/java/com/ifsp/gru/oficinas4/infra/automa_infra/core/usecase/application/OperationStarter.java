package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.deployment.DeploymentRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;

/** Dispara a tarefa assíncrona e, se ela nem chegar a começar (ex.: fila cheia), desfaz o estado. */
@Slf4j
final class OperationStarter {

    private OperationStarter() {
    }

    static void start(Runnable job, Application app, Deployment deployment, String failedStatus,
                      ApplicationRepositoryPort applicationRepository, DeploymentRepositoryPort deploymentRepository) {
        try {
            job.run();
        } catch (RuntimeException e) {
            log.error("Não foi possível agendar a operação da App ID {}: {}", app.getId(), e.getMessage(), e);

            app.setStatus(failedStatus);
            app.setUpdatedAt(LocalDateTime.now());
            applicationRepository.save(app);

            deployment.setStatus(Deployment.STATUS_FAILED);
            deployment.setErrorMessage("A operação não pôde ser iniciada (servidor ocupado).");
            deployment.setFinishedAt(LocalDateTime.now());
            deploymentRepository.save(deployment);

            throw new BusinessException("Não foi possível iniciar a operação agora. Tente novamente em instantes.");
        }
    }
}
