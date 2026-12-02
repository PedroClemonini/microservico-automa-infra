package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.repository;

import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.entity.ApplicationResourceJpaEntity;
import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.persistence.entity.ResourceJpaEntity;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface ApplicationResourceRepository extends JpaRepository<ApplicationResourceJpaEntity, Long> {


    Page<ApplicationResourceJpaEntity> findByApplicationCreatedById(Long createdById, Pageable pageable);


    boolean existsByResourcesId(Long resourceId);


    boolean existsByApplicationIdAndResourcesId(Long applicationId, Long resourceId);

    List<ApplicationResourceJpaEntity> findAllByApplicationId(Long applicationId);

    @Transactional
    void deleteByApplicationId(Long applicationId);
    List<ApplicationResource> findByApplicationId(Long applicationId);

    @Transactional
    @org.springframework.data.jpa.repository.Modifying
    @Query("update ApplicationResourceJpaEntity l set l.appliedAt = :appliedAt, l.lastError = null, l.failedAt = null where l.id in :ids")
    int markApplied(@Param("ids") java.util.Collection<Long> ids, @Param("appliedAt") java.time.LocalDateTime appliedAt);

    @Transactional
    @org.springframework.data.jpa.repository.Modifying
    @Query("update ApplicationResourceJpaEntity l set l.appliedAt = null, l.lastError = :error, l.failedAt = :failedAt where l.id = :id")
    int markFailed(@Param("id") Long id, @Param("error") String error, @Param("failedAt") java.time.LocalDateTime failedAt);

    @Transactional
    @org.springframework.data.jpa.repository.Modifying
    @Query("update ApplicationResourceJpaEntity l set l.appliedAt = null, l.lastError = null, l.failedAt = null where l.application.id = :applicationId")
    int resetByApplicationId(@Param("applicationId") Long applicationId);

    @Transactional
    @org.springframework.data.jpa.repository.Modifying
    @Query("update ApplicationResourceJpaEntity l set l.appliedAt = null where l.resources.id = :resourceId and l.appliedAt is not null")
    int markPendingByResourceId(@Param("resourceId") Long resourceId);
}