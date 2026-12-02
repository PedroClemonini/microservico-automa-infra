package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.deployment;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.deployment.DeploymentRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application.GetApplicationUseCase;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GetDeploymentUseCase {

    private final GetApplicationUseCase getApplicationUseCase;
    private final DeploymentRepositoryPort deploymentRepository;

    @Transactional(readOnly = true)
    public Deployment execute(Long applicationId, Long deploymentId, Long requestingUserId) {
        getApplicationUseCase.execute(applicationId, requestingUserId); // valida existência e dono
        return deploymentRepository.findById(deploymentId)
                .filter(d -> d.getApplicationId().equals(applicationId))
                .orElseThrow(() -> new ResourceNotFoundException("Execução não encontrada: " + deploymentId));
    }
}
