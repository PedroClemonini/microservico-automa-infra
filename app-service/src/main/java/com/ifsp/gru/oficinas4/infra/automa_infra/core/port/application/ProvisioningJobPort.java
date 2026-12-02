package com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application;

/**
 * Dispara, em segundo plano, as operações de infraestrutura de uma Application.
 * O núcleo só conhece esta porta; a implementação (assíncrona, com WebSocket e Terraform)
 * fica na camada de adapters.
 */
public interface ProvisioningJobPort {

    void startDeploy(Long applicationId, Long deploymentId, Long userId);

    void startDestroy(Long applicationId, Long deploymentId, Long userId);

    /** Só Ansible: aplica a configuração na VM existente. */
    void startConfigure(Long applicationId, Long deploymentId, Long userId);
}
