package com.ifsp.gru.oficinas4.infra.automa_infra.core.port.quota;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ResourceQuota;

import java.util.List;
import java.util.Optional;

public interface ResourceQuotaRepositoryPort {
    Optional<ResourceQuota> findByUserId(Long userId);
    List<ResourceQuota> findAll();
    ResourceQuota save(ResourceQuota quota);
    void deleteByUserId(Long userId);
}
