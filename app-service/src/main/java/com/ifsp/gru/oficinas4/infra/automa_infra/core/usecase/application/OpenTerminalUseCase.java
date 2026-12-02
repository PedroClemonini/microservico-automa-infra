package com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.ApplicationStatus;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ApplicationRepositoryPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.TerminalAccessPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.TerminalAccessPort.TerminalTicket;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.usecase.security.AccessPolicy;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Terminal no navegador: só o dono da aplicação ou um administrador, com a VM implantada e gerenciável.
 * Devolve um bilhete de uso único (o JWT não vai na URL do WebSocket); o terminal-service entra na VM como o
 * usuário da aplicação, com um certificado SSH de poucos minutos.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OpenTerminalUseCase {

    private final ApplicationRepositoryPort applicationRepository;
    private final AccessPolicy accessPolicy;
    private final TerminalAccessPort terminal;

    public TerminalTicket execute(Long applicationId, Long userId, String actorLabel) {
        Application app = ApplicationAccess.findAccessible(applicationRepository, accessPolicy, applicationId, userId,
                "abrir o terminal de");
        if (!ApplicationStatus.DEPLOYED.equals(app.getStatus()) || app.getIpAddress() == null) {
            throw new BusinessException("O terminal só abre com a aplicação implantada e com IP.");
        }
        if (!app.isManageable()) {
            throw new BusinessException("Esta VM foi criada antes do gerenciamento por Ansible: recrie a infraestrutura "
                    + "para usar o terminal.");
        }
        log.info("Terminal da App ID {} ({}) aberto pelo usuário {}", applicationId, app.getIpAddress(), userId);
        return terminal.openTicket(app, userId, actorLabel);
    }
}
