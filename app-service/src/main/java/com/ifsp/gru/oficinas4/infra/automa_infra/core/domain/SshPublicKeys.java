package com.ifsp.gru.oficinas4.infra.automa_infra.core.domain;

import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Regras das chaves SSH públicas de uma aplicação: uma chave por linha, no formato OpenSSH
 * ("tipo base64 [comentário]"). Elas vão para o ssh_authorized_keys do usuário no cloud-init,
 * então nada além de uma chave válida por linha é aceito.
 */
public final class SshPublicKeys {

    public static final int MAX_KEYS = 10;

    private static final Pattern KEY = Pattern.compile(
            "^(ssh-ed25519|ssh-rsa|ecdsa-sha2-nistp(256|384|521)|sk-ssh-ed25519@openssh\\.com|sk-ecdsa-sha2-nistp256@openssh\\.com)"
                    + " [A-Za-z0-9+/]+={0,3}( [^\\p{Cntrl}]{0,200})?$");

    private SshPublicKeys() {
    }

    /** Divide o texto em chaves (ignora linhas vazias) e valida cada uma. */
    public static List<String> parse(String text) {
        List<String> keys = new ArrayList<>();
        if (text == null) {
            return keys;
        }
        String[] lines = text.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim().replaceAll("\\s+", " ");
            if (line.isEmpty()) {
                continue;
            }
            if (!KEY.matcher(line).matches()) {
                throw new BusinessException("Chave SSH inválida na linha " + (i + 1)
                        + ": use uma chave pública OpenSSH (ex.: \"ssh-ed25519 AAAA... usuario@maquina\"). Nunca cole a chave privada.");
            }
            if (!keys.contains(line)) {
                keys.add(line);
            }
        }
        if (keys.size() > MAX_KEYS) {
            throw new BusinessException("Informe no máximo " + MAX_KEYS + " chaves SSH.");
        }
        return keys;
    }

    /** Valida e devolve as chaves normalizadas, uma por linha (null se não houver nenhuma). */
    public static String normalize(String text) {
        List<String> keys = parse(text);
        return keys.isEmpty() ? null : String.join("\n", keys);
    }
}
