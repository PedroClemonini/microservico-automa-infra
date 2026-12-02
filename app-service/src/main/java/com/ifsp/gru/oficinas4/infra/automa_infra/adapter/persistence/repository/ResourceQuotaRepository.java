package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.repository;

import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.entity.ResourceQuotaJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResourceQuotaRepository extends JpaRepository<ResourceQuotaJpaEntity, Long> {
}
