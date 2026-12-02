package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationStatus;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.applicationResources.ApplicationResourceRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.deployment.DeploymentRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeleteApplicationUseCase {

    private final ApplicationRepositoryPort applicationRepository;
    private final AccessPolicy accessPolicy;
    private final ApplicationResourceRepositoryPort applicationResourceRepository;
    private final DeploymentRepositoryPort deploymentRepository;

    @Transactional
    public void execute(Long applicationId, Long requestingUserId) {
        Application app = ApplicationAccess.findAccessible(applicationRepository, accessPolicy, applicationId, requestingUserId, "excluir");

        if (ApplicationStatus.isBusy(app.getStatus())) {
            throw new BusinessException("Aguarde a operação em andamento terminar antes de excluir a aplicação.");
        }
        if (ApplicationStatus.mayHaveInfrastructure(app.getStatus())) {
            throw new BusinessException(
                    "Esta aplicação ainda pode ter uma VM no Proxmox. Remova a infraestrutura (destroy) antes de excluí-la.");
        }

        applicationResourceRepository.deleteByApplicationId(applicationId);
        deploymentRepository.deleteByApplicationId(applicationId);
        applicationRepository.delete(applicationId);
    }
}
