package com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;

import java.util.Optional;

/** Terminal das VMs no navegador (terminal-service). */
public interface TerminalAccessPort {

    /** Bilhete de uso único para o navegador abrir o WebSocket do terminal. */
    record TerminalTicket(String ticket, int expiresInSeconds) {
    }

    TerminalTicket openTicket(Application app, Long actorId, String actorLabel);

    /** Chave pública da CA do terminal, que o Ansible instala nas VMs; vazio se o terminal não estiver configurado. */
    Optional<String> caPublicKey();
}
