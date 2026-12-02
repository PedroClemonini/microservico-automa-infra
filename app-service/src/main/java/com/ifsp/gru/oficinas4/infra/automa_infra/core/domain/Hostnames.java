package com.ifsp.gru.oficinas4.infra.automa_infra.core.domain;

import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Hostname da VM (vai para o cloud-init) e nome da VM no Proxmox.
 */
public final class Hostnames {

    /** Rótulo DNS (RFC 1123): letras minúsculas, dígitos e hífen, sem hífen nas pontas, até 63. */
    private static final Pattern LABEL = Pattern.compile("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$");

    private Hostnames() {
    }

    /** Usuários que a aplicação não pode usar como usuário SSH (o "automa" é o usuário de serviço do Ansible). */
    public static void checkSshUser(String sshUser) {
        if (sshUser != null && java.util.Set.of("automa", "root").contains(sshUser)) {
            throw new BusinessException("O usuário SSH \"" + sshUser + "\" é reservado pelo sistema. Escolha outro nome.");
        }
    }

    /** Valida o hostname informado. Vazio/nulo = sem hostname próprio (usa o nome da VM). */
    public static String normalize(String hostname) {
        if (hostname == null || hostname.isBlank()) {
            return null;
        }
        String value = hostname.trim().toLowerCase();
        if (!LABEL.matcher(value).matches()) {
            throw new BusinessException("Hostname inválido: use letras minúsculas, números e hífen (até 63), "
                    + "sem começar ou terminar com hífen. Ex.: web-01");
        }
        return value;
    }

    /**
     * Nome da VM no Proxmox (formato DNS): "app-<id>-<nome>", até 63 caracteres.
     * O prefixo com o id mantém o nome único e fácil de achar.
     */
    public static String vmName(Application application) {
        String base = slug(application.getName());
        String prefix = "app-" + application.getId();
        String name = base.isEmpty() ? prefix : prefix + "-" + base;
        if (name.length() > 63) {
            name = name.substring(0, 63).replaceAll("-+$", "");
        }
        return name;
    }

    /** Hostname efetivo: o escolhido ou, sem ele, o nome da VM. */
    public static String effective(Application application) {
        return application.getHostname() != null ? application.getHostname() : vmName(application);
    }

    static String slug(String text) {
        return Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
    }
}
