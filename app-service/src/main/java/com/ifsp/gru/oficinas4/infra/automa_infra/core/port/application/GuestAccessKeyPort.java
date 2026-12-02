package com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application;

/**
 * Chave SSH de gerenciamento de cada VM (uma por aplicação). A privada fica só no serviço de configuração;
 * aqui só circula a pública, que vai no cloud-init para o usuário de serviço.
 */
public interface GuestAccessKeyPort {

    /** Usuário de serviço criado pelo cloud-init em toda VM; o serviço de configuração entra por ele. */
    String SERVICE_USER = "automa";

    /** Chave pública da aplicação (criada na primeira vez). */
    String publicKey(Long applicationId);

    /** Apaga a chave (a VM deixou de existir). */
    void delete(Long applicationId);
}
