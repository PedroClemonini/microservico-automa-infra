package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationStatus;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ProvisioningJobPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.deployment.DeploymentRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.quota.ResourceQuotaService;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Inicia o deploy. Propositalmente SEM @Transactional: cada save é confirmado na hora,
 * para que a tarefa assíncrona já encontre o status DEPLOYING e o registro de Deployment.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeployApplicationUseCase {

    private final ApplicationRepositoryPort applicationRepository;
    private final AccessPolicy accessPolicy;
    private final DeploymentRepositoryPort deploymentRepository;
    private final ProvisioningJobPort provisioningJobPort;
    private final ResourceQuotaService quotaService;

    public Application execute(Long applicationId, Long userId) {
        Application app = ApplicationAccess.findAccessible(applicationRepository, accessPolicy, applicationId, userId, "fazer o deploy de");

        if (ApplicationStatus.isBusy(app.getStatus())) {
            throw new BusinessException("Já existe uma operação em andamento para esta aplicação.");
        }

        // Se um admin reduziu a cota, o usuário precisa se ajustar antes de criar/alterar a VM
        quotaService.checkWithinQuota(app.getCreatedById());

        log.info("Deploy solicitado para App ID {} pelo usuário {}", applicationId, userId);

        app.setStatus(ApplicationStatus.DEPLOYING);
        app.setUpdatedAt(LocalDateTime.now());
        Application saved = applicationRepository.save(app);

        Deployment deployment = deploymentRepository.save(
                Deployment.start(applicationId, Deployment.OPERATION_DEPLOY, userId));

        OperationStarter.start(
                () -> provisioningJobPort.startDeploy(applicationId, deployment.getId(), userId),
                saved, deployment, ApplicationStatus.DEPLOY_FAILED,
                applicationRepository, deploymentRepository);

        return saved;
    }
}
