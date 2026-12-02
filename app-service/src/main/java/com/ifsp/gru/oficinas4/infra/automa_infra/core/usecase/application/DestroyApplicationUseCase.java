package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationStatus;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ProvisioningJobPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.deployment.DeploymentRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/** Remove a VM da aplicação no Proxmox (terraform destroy). Sem @Transactional pelo mesmo motivo do deploy. */
@Slf4j
@Service
@RequiredArgsConstructor
public class DestroyApplicationUseCase {

    private final ApplicationRepositoryPort applicationRepository;
    private final AccessPolicy accessPolicy;
    private final DeploymentRepositoryPort deploymentRepository;
    private final ProvisioningJobPort provisioningJobPort;

    public Application execute(Long applicationId, Long userId) {
        Application app = ApplicationAccess.findAccessible(applicationRepository, accessPolicy, applicationId, userId, "remover a infraestrutura de");

        if (ApplicationStatus.isBusy(app.getStatus())) {
            throw new BusinessException("Já existe uma operação em andamento para esta aplicação.");
        }
        if (!ApplicationStatus.mayHaveInfrastructure(app.getStatus())) {
            throw new BusinessException("Não há infraestrutura provisionada para esta aplicação.");
        }

        log.info("Destroy solicitado para App ID {} pelo usuário {}", applicationId, userId);

        app.setStatus(ApplicationStatus.DESTROYING);
        app.setUpdatedAt(LocalDateTime.now());
        Application saved = applicationRepository.save(app);

        Deployment deployment = deploymentRepository.save(
                Deployment.start(applicationId, Deployment.OPERATION_DESTROY, userId));

        OperationStarter.start(
                () -> provisioningJobPort.startDestroy(applicationId, deployment.getId(), userId),
                saved, deployment, ApplicationStatus.DESTROY_FAILED,
                applicationRepository, deploymentRepository);

        return saved;
    }
}
