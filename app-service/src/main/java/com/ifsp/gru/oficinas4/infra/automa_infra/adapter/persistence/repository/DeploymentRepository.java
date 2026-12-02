package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.repository;

import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.entity.DeploymentJpaEntity;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface DeploymentRepository extends JpaRepository<DeploymentJpaEntity, Long> {

    /** Lista sem carregar a coluna de log (que pode ser grande). */
    @Query(value = """
            select new com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment(
                d.id, d.applicationId, d.operation, d.status, d.triggeredById,
                d.ipAddress, d.errorMessage, cast(null as String), d.startedAt, d.finishedAt)
            from DeploymentJpaEntity d
            where d.applicationId = :applicationId
            order by d.startedAt desc
            """,
            countQuery = "select count(d) from DeploymentJpaEntity d where d.applicationId = :applicationId")
    Page<Deployment> findSummariesByApplicationId(Long applicationId, Pageable pageable);

    List<DeploymentJpaEntity> findByStatus(String status);

    @Transactional
    void deleteByApplicationId(Long applicationId);
}
