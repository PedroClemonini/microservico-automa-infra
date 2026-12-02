package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence;

import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.entity.DeploymentJpaEntity;
import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.repository.DeploymentRepository;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.deployment.DeploymentRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class DeploymentPersistenceAdapter implements DeploymentRepositoryPort {

    private final DeploymentRepository repository;

    @Override
    public Deployment save(Deployment deployment) {
        return toDomain(repository.save(toEntity(deployment)));
    }

    @Override
    public Optional<Deployment> findById(Long id) {
        return repository.findById(id).map(this::toDomain);
    }

    @Override
    public Page<Deployment> findSummariesByApplicationId(Long applicationId, Pageable pageable) {
        // A ordenação é fixa na query (mais recentes primeiro); ignora o sort enviado pelo cliente
        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return repository.findSummariesByApplicationId(applicationId, unsorted);
    }

    @Override
    public List<Deployment> findByStatus(String status) {
        return repository.findByStatus(status).stream().map(this::toDomain).toList();
    }

    @Override
    public void deleteByApplicationId(Long applicationId) {
        repository.deleteByApplicationId(applicationId);
    }

    private DeploymentJpaEntity toEntity(Deployment d) {
        DeploymentJpaEntity e = new DeploymentJpaEntity();
        e.setId(d.getId());
        e.setApplicationId(d.getApplicationId());
        e.setOperation(d.getOperation());
        e.setStatus(d.getStatus());
        e.setTriggeredById(d.getTriggeredById());
        e.setIpAddress(d.getIpAddress());
        e.setErrorMessage(d.getErrorMessage());
        e.setLog(d.getLog());
        e.setStartedAt(d.getStartedAt());
        e.setFinishedAt(d.getFinishedAt());
        return e;
    }

    private Deployment toDomain(DeploymentJpaEntity e) {
        return new Deployment(e.getId(), e.getApplicationId(), e.getOperation(), e.getStatus(),
                e.getTriggeredById(), e.getIpAddress(), e.getErrorMessage(), e.getLog(),
                e.getStartedAt(), e.getFinishedAt());
    }
}
