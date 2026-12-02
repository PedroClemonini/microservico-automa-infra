package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.deployment;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.deployment.DeploymentRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application.GetApplicationUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ListDeploymentsUseCase {

    private final GetApplicationUseCase getApplicationUseCase;
    private final DeploymentRepositoryPort deploymentRepository;

    @Transactional(readOnly = true)
    public Page<Deployment> execute(Long applicationId, Long requestingUserId, Pageable pageable) {
        getApplicationUseCase.execute(applicationId, requestingUserId); // valida existência e dono
        return deploymentRepository.findSummariesByApplicationId(applicationId, pageable);
    }
}
