package com.ifsp.gru.oficinas4.infra.automa_infra.core.port.applicationResources;


import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface ApplicationResourceRepositoryPort {

    ApplicationResource save(ApplicationResource applicationResource);

    Optional<ApplicationResource> findById(Long id);

    void deleteById(Long id);

    boolean existsById(Long id);

    boolean existsByApplicationIdAndResourceId(Long applicationId, Long resourceId);

    Page<ApplicationResource> findAll(Pageable pageable);

    List<ApplicationResource> findByApplicationId(Long applicationId);

    long count();

    Page<ApplicationResource> findByApplicationCreatedById(Long createdById, Pageable pageable);

    boolean existsByResourceId(Long resourceId);

    void deleteByApplicationId(Long applicationId);

    /** Os comandos rodaram com sucesso na VM: aplicado, e limpa a falha anterior. */
    void markApplied(java.util.Collection<Long> linkIds, java.time.LocalDateTime appliedAt);

    /** Os comandos falharam: o vínculo fica pendente e guarda a saída do erro. */
    void markFailed(Long linkId, String error, java.time.LocalDateTime failedAt);

    /** Todos os vínculos da aplicação voltam a pendente, sem falhas (a VM deixou de existir). */
    void clearAppliedByApplicationId(Long applicationId);

    /** Os comandos do recurso mudaram: onde já estava aplicado volta a pendente. Devolve quantos vínculos mudaram. */
    int markPendingByResourceId(Long resourceId);
}