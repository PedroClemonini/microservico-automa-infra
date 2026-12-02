package com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;

import java.util.List;
import java.util.function.Consumer;

public interface ProvisioningPort {

    /**
     * Cria (ou atualiza) a infraestrutura da aplicação.
     *
     * @param logSink recebe cada linha de saída da ferramenta, já sem segredos
     */
    ProvisioningResult provision(Application application, Consumer<String> logSink);

    /** Remove toda a infraestrutura criada para a aplicação. */
    void deprovision(Application application, Consumer<String> logSink);

    /**
     * @param vmId      VMID no Proxmox (null se não foi possível ler o output)
     * @param vmCreated a VM foi criada nesta execução (o Ansible instala todos os recursos em seguida); false = VM existente atualizada
     */
    record ProvisioningResult(String publicIp, Integer vmId, boolean vmCreated) {}
}
