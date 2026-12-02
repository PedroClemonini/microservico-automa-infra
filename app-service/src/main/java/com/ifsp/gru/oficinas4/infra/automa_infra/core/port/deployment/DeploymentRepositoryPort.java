package com.ifsp.gru.oficinas4.infra.automa_infra.core.port.deployment;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface DeploymentRepositoryPort {

    Deployment save(Deployment deployment);

    Optional<Deployment> findById(Long id);

    /** Histórico da aplicação, sem o conteúdo do log (mais recentes primeiro). */
    Page<Deployment> findSummariesByApplicationId(Long applicationId, Pageable pageable);

    List<Deployment> findByStatus(String status);

    void deleteByApplicationId(Long applicationId);
}
