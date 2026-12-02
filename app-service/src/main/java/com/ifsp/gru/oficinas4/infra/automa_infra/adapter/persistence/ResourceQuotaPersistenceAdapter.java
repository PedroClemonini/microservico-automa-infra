package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence;

import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.entity.ResourceQuotaJpaEntity;
import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.repository.ResourceQuotaRepository;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ResourceQuota;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.quota.ResourceQuotaRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class ResourceQuotaPersistenceAdapter implements ResourceQuotaRepositoryPort {

    private final ResourceQuotaRepository repository;

    @Override
    public Optional<ResourceQuota> findByUserId(Long userId) {
        return repository.findById(userId).map(ResourceQuotaPersistenceAdapter::toDomain);
    }

    @Override
    public List<ResourceQuota> findAll() {
        return repository.findAll().stream().map(ResourceQuotaPersistenceAdapter::toDomain).toList();
    }

    @Override
    public ResourceQuota save(ResourceQuota quota) {
        ResourceQuotaJpaEntity entity = repository.findById(quota.getUserId()).orElseGet(ResourceQuotaJpaEntity::new);
        entity.setUserId(quota.getUserId());
        entity.setCpuCores(quota.getCpuCores());
        entity.setMemoryMb(quota.getMemoryMb());
        entity.setDiskGb(quota.getDiskGb());
        entity.setUpdatedAt(quota.getUpdatedAt());
        return toDomain(repository.save(entity));
    }

    @Override
    public void deleteByUserId(Long userId) {
        repository.deleteById(userId);
    }

    private static ResourceQuota toDomain(ResourceQuotaJpaEntity e) {
        return new ResourceQuota(e.getUserId(), e.getCpuCores(), e.getMemoryMb(), e.getDiskGb(), e.getUpdatedAt());
    }
}
