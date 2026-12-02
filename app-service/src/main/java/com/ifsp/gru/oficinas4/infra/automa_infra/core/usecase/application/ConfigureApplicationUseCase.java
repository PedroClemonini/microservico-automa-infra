package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationStatus;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ProvisioningJobPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.deployment.DeploymentRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * "Aplicar configuração": roda só o Ansible na VM existente (hostname, usuário, senha, chaves e recursos pendentes),
 * sem passar pelo Terraform. Sem @Transactional pelo mesmo motivo do deploy.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConfigureApplicationUseCase {

    private final ApplicationRepositoryPort applicationRepository;
    private final AccessPolicy accessPolicy;
    private final DeploymentRepositoryPort deploymentRepository;
    private final ProvisioningJobPort provisioningJobPort;

    public Application execute(Long applicationId, Long userId) {
        Application app = ApplicationAccess.findAccessible(applicationRepository, accessPolicy, applicationId, userId, "configurar");

        if (ApplicationStatus.isBusy(app.getStatus())) {
            throw new BusinessException("Já existe uma operação em andamento para esta aplicação.");
        }
        if (!ApplicationStatus.DEPLOYED.equals(app.getStatus()) || app.getVmId() == null || app.getIpAddress() == null) {
            throw new BusinessException("A aplicação precisa estar implantada, com VM e IP, para aplicar a configuração.");
        }
        if (!app.isManageable()) {
            throw new BusinessException("Esta VM foi criada antes do gerenciamento por Ansible. Remova a infraestrutura e "
                    + "faça o deploy para recriá-la com o acesso de gerenciamento.");
        }

        log.info("Configuração (Ansible) solicitada para App ID {} pelo usuário {}", applicationId, userId);

        app.setStatus(ApplicationStatus.CONFIGURING);
        app.setUpdatedAt(LocalDateTime.now());
        Application saved = applicationRepository.save(app);

        Deployment deployment = deploymentRepository.save(
                Deployment.start(applicationId, Deployment.OPERATION_CONFIGURE, userId));

        OperationStarter.start(
                () -> provisioningJobPort.startConfigure(applicationId, deployment.getId(), userId),
                saved, deployment, ApplicationStatus.DEPLOYED,
                applicationRepository, deploymentRepository);

        return saved;
    }
}
