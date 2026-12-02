package com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;

import java.util.List;
import java.util.function.Consumer;

/**
 * Configura o sistema DENTRO de uma VM já criada (implementação: ansible-service, por SSH com a chave da VM).
 * Aplica hostname, usuário (sudo, senha, chaves SSH) e roda os recursos pendentes.
 */
public interface GuestConfigurationPort {

    /**
     * Lança exceção se a configuração básica (conexão, hostname, usuário, chaves) falhar. Falha de um recurso
     * NÃO lança: os demais continuam e o resultado de cada um volta em {@link Result}.
     *
     * @param pendingResources recursos ainda não aplicados nesta VM, na ordem em que devem rodar
     * @param logSink          cada linha de saída, já sem segredos
     */
    Result configure(Application application, List<ResourceStep> pendingResources, Consumer<String> logSink);

    /**
     * @param kind         SCRIPT (commands) ou ANSIBLE (ansibleTasks, YAML validado)
     */
    record ResourceStep(Long linkId, String name, String kind, List<String> commands, String ansibleTasks) {
    }

    /** @param output final da saída do recurso quando falhou (nulo se deu certo) */
    record StepResult(ResourceStep step, boolean ok, String output) {
    }

    record Result(List<StepResult> steps) {
        public List<StepResult> failed() {
            return steps.stream().filter(s -> !s.ok()).toList();
        }
    }
}
