package com.ifsp.gru.oficinas4.infra.automa_infra.core.domain;

import java.util.Set;

/**
 * Estados possíveis de uma Application. Só o fluxo de deploy/destroy altera o status;
 * o cliente nunca o define diretamente.
 */
public final class ApplicationStatus {

    public static final String DRAFT = "DRAFT";
    public static final String DEPLOYING = "DEPLOYING";
    public static final String DEPLOYED = "DEPLOYED";
    public static final String DEPLOYED_NO_IP = "DEPLOYED_NO_IP";
    public static final String DEPLOY_FAILED = "DEPLOY_FAILED";
    public static final String DESTROYING = "DESTROYING";
    public static final String DESTROYED = "DESTROYED";
    public static final String DESTROY_FAILED = "DESTROY_FAILED";
    /** Ansible aplicando mudanças dentro da VM; ao terminar volta para DEPLOYED. */
    public static final String CONFIGURING = "CONFIGURING";

    /** Há uma operação (Terraform ou Ansible) em andamento: nada mais pode ser disparado. */
    private static final Set<String> BUSY = Set.of(DEPLOYING, DESTROYING, CONFIGURING);

    /** Pode existir infraestrutura criada no Proxmox (inclusive parcial, após falha). */
    private static final Set<String> MAY_HAVE_INFRASTRUCTURE =
            Set.of(DEPLOYED, DEPLOYED_NO_IP, DEPLOY_FAILED, DESTROY_FAILED);

    private ApplicationStatus() {
    }

    public static boolean isBusy(String status) {
        return status != null && BUSY.contains(status);
    }

    public static boolean mayHaveInfrastructure(String status) {
        return status != null && MAY_HAVE_INFRASTRUCTURE.contains(status);
    }
}
