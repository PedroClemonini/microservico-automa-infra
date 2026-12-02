package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.infrastructure.configuration;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationStatus;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.deployment.DeploymentRepositoryPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Se o serviço reiniciar no meio de um deploy/destroy, a aplicação ficaria presa em
 * DEPLOYING/DESTROYING para sempre (sem poder redeployar nem excluir). Na subida,
 * marca essas operações como falhas para que o usuário possa tentar de novo.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InterruptedOperationsRecovery {

    private static final String INTERRUPTED = "Operação interrompida por reinício do serviço.";

    private final ApplicationRepositoryPort applicationRepository;
    private final DeploymentRepositoryPort deploymentRepository;

    @EventListener(ApplicationReadyEvent.class)
    public void recover() {
        LocalDateTime now = LocalDateTime.now();

        List<Application> stuck = applicationRepository.findAllByStatusIn(
                List.of(ApplicationStatus.DEPLOYING, ApplicationStatus.DESTROYING, ApplicationStatus.CONFIGURING));
        for (Application app : stuck) {
            app.setStatus(switch (app.getStatus()) {
                case ApplicationStatus.DEPLOYING -> ApplicationStatus.DEPLOY_FAILED;
                // Configuração interrompida: a VM continua existindo
                case ApplicationStatus.CONFIGURING -> ApplicationStatus.DEPLOYED;
                default -> ApplicationStatus.DESTROY_FAILED;
            });
            app.setUpdatedAt(now);
            applicationRepository.save(app);
        }

        List<Deployment> running = deploymentRepository.findByStatus(Deployment.STATUS_RUNNING);
        for (Deployment d : running) {
            d.setStatus(Deployment.STATUS_FAILED);
            d.setErrorMessage(INTERRUPTED);
            d.setFinishedAt(now);
            deploymentRepository.save(d);
        }

        if (!stuck.isEmpty() || !running.isEmpty()) {
            log.warn("{} aplicação(ões) e {} execução(ões) interrompidas foram marcadas como falha.", stuck.size(), running.size());
        }
    }
}
