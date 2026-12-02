package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.infrastructure.configuration;

import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.web.application.mapper.ApplicationWebMapper;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationStatus;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Deployment;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ProvisioningJobPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ProvisioningPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.applicationResources.ApplicationResourceRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.deployment.DeploymentRepositoryPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Executa deploy/destroy em segundo plano e avisa SOMENTE o dono da aplicação via WebSocket.
 *
 * Destinos STOMP (o cliente assina com o prefixo /user):
 *  - /user/queue/deploy-progress : etapas e porcentagem
 *  - /user/queue/deploy-log      : cada linha de saída do Terraform
 *  - /user/queue/deploy-status   : estado final da aplicação (ApplicationResponse)
 *
 * Não usa @Transactional de propósito: a operação pode levar vários minutos e não deve
 * segurar uma conexão do banco; cada save é confirmado individualmente.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ProvisioningAsyncService implements ProvisioningJobPort {

    /** Limite do log guardado no banco por execução (mantém o final, que é o mais útil). */
    private static final int MAX_LOG_CHARS = 1_000_000;

    private final SimpMessagingTemplate messagingTemplate;
    private final ApplicationResourceRepositoryPort applicationResourceRepository;
    private final ApplicationRepositoryPort applicationRepository;
    private final DeploymentRepositoryPort deploymentRepository;
    private final ProvisioningPort provisioningPort;
    private final ApplicationWebMapper mapper;

    @Async
    @Override
    public void startDeploy(Long applicationId, Long deploymentId, Long userId) {
        Application app = applicationRepository.findById(applicationId).orElse(null);
        Deployment deployment = deploymentRepository.findById(deploymentId).orElse(null);
        if (app == null || deployment == null) {
            log.error("Deploy abortado: aplicação {} ou execução {} não encontrada.", applicationId, deploymentId);
            return;
        }

        OperationLog opLog = new OperationLog(userId, applicationId, deploymentId);
        try {
            notifyProgress(userId, app.getId(), deploymentId, Deployment.OPERATION_DEPLOY, 10, ApplicationStatus.DEPLOYING, "Carregando configurações...");
            List<List<String>> resourcesList = applicationResourceRepository.findCodeSnippetsByApplicationId(applicationId);

            notifyProgress(userId, app.getId(), deploymentId, Deployment.OPERATION_DEPLOY, 30, ApplicationStatus.DEPLOYING, "Provisionando infraestrutura...");
            ProvisioningPort.ProvisioningResult result = provisioningPort.provision(app, resourcesList, opLog);

            app.setIpAddress(result.publicIp());
            app.setLastDeployedAt(LocalDateTime.now());
            deployment.setIpAddress(result.publicIp());
            deployment.setStatus(Deployment.STATUS_SUCCEEDED);

            if (result.publicIp() != null) {
                app.setStatus(ApplicationStatus.DEPLOYED);
                notifyProgress(userId, app.getId(), deploymentId, Deployment.OPERATION_DEPLOY, 100, ApplicationStatus.DEPLOYED, "Deploy concluído! IP: " + result.publicIp());
            } else {
                app.setStatus(ApplicationStatus.DEPLOYED_NO_IP);
                notifyProgress(userId, app.getId(), deploymentId, Deployment.OPERATION_DEPLOY, 100, ApplicationStatus.DEPLOYED_NO_IP, "Deploy concluído (sem IP público).");
            }
        } catch (Exception e) {
            log.error("Erro no deploy da App ID {}: {}", applicationId, e.getMessage(), e);
            app.setStatus(ApplicationStatus.DEPLOY_FAILED);
            deployment.setStatus(Deployment.STATUS_FAILED);
            deployment.setErrorMessage(e.getMessage());
            notifyProgress(userId, app.getId(), deploymentId, Deployment.OPERATION_DEPLOY, -1, ApplicationStatus.DEPLOY_FAILED, "Falha no deploy: " + e.getMessage());
        }

        finish(app, deployment, opLog, userId);
    }

    @Async
    @Override
    public void startDestroy(Long applicationId, Long deploymentId, Long userId) {
        Application app = applicationRepository.findById(applicationId).orElse(null);
        Deployment deployment = deploymentRepository.findById(deploymentId).orElse(null);
        if (app == null || deployment == null) {
            log.error("Destroy abortado: aplicação {} ou execução {} não encontrada.", applicationId, deploymentId);
            return;
        }

        OperationLog opLog = new OperationLog(userId, applicationId, deploymentId);
        try {
            notifyProgress(userId, app.getId(), deploymentId, Deployment.OPERATION_DESTROY, 20, ApplicationStatus.DESTROYING, "Removendo infraestrutura...");
            provisioningPort.deprovision(app, opLog);

            app.setStatus(ApplicationStatus.DESTROYED);
            app.setIpAddress(null);
            deployment.setStatus(Deployment.STATUS_SUCCEEDED);
            notifyProgress(userId, app.getId(), deploymentId, Deployment.OPERATION_DESTROY, 100, ApplicationStatus.DESTROYED, "Infraestrutura removida.");
        } catch (Exception e) {
            log.error("Erro no destroy da App ID {}: {}", applicationId, e.getMessage(), e);
            app.setStatus(ApplicationStatus.DESTROY_FAILED);
            deployment.setStatus(Deployment.STATUS_FAILED);
            deployment.setErrorMessage(e.getMessage());
            notifyProgress(userId, app.getId(), deploymentId, Deployment.OPERATION_DESTROY, -1, ApplicationStatus.DESTROY_FAILED, "Falha ao remover a infraestrutura: " + e.getMessage());
        }

        finish(app, deployment, opLog, userId);
    }

    private void finish(Application app, Deployment deployment, OperationLog opLog, Long userId) {
        LocalDateTime now = LocalDateTime.now();
        app.setUpdatedAt(now);
        Application savedApp = applicationRepository.save(app);

        deployment.setLog(opLog.content());
        deployment.setFinishedAt(now);
        deploymentRepository.save(deployment);

        messagingTemplate.convertAndSendToUser(String.valueOf(userId), "/queue/deploy-status", mapper.toResponse(savedApp));
        log.info("Operação {} da App ID {} finalizada com status {}", deployment.getOperation(), app.getId(), savedApp.getStatus());
    }

    private void notifyProgress(Long userId, Long appId, Long deploymentId, String operation,
                                int progress, String status, String message) {
        messagingTemplate.convertAndSendToUser(
                String.valueOf(userId),
                "/queue/deploy-progress",
                Map.of(
                        "applicationId", appId,
                        "deploymentId", deploymentId,
                        "operation", operation,
                        "progress", progress,
                        "status", status,
                        "message", message == null ? "" : message,
                        "timestamp", Instant.now()
                )
        );
    }

    /** Acumula o log da execução e repassa cada linha ao dono em tempo real. */
    private final class OperationLog implements Consumer<String> {
        private final Long userId;
        private final Long applicationId;
        private final Long deploymentId;
        private final StringBuilder buffer = new StringBuilder();
        private boolean truncated;

        private OperationLog(Long userId, Long applicationId, Long deploymentId) {
            this.userId = userId;
            this.applicationId = applicationId;
            this.deploymentId = deploymentId;
        }

        @Override
        public void accept(String line) {
            log.info("[app {}] {}", applicationId, line);
            buffer.append(line).append('\n');
            if (buffer.length() > MAX_LOG_CHARS) {
                buffer.delete(0, buffer.length() - MAX_LOG_CHARS);
                truncated = true;
            }
            messagingTemplate.convertAndSendToUser(
                    String.valueOf(userId),
                    "/queue/deploy-log",
                    Map.of("applicationId", applicationId, "deploymentId", deploymentId, "line", line));
        }

        String content() {
            return truncated ? "[... início do log omitido ...]\n" + buffer : buffer.toString();
        }
    }
}
