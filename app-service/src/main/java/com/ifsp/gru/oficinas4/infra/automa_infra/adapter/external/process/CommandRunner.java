package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.process;

import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Executa uma CLI externa (Terraform, Ansible) entregando cada linha de saída (stdout + stderr)
 * em tempo real, com tempo limite. Segredos chegam só pelo {@code env} da chamada.
 */
@Slf4j
public final class CommandRunner {

    private CommandRunner() {
    }

    /** Variáveis do sistema repassadas aos processos filhos (sem segredos). */
    private static final List<String> INHERITED_ENV = List.of("PATH", "HOME", "TMPDIR", "LANG", "LC_ALL", "SSH_AUTH_SOCK",
            "HTTP_PROXY", "HTTPS_PROXY", "NO_PROXY", "http_proxy", "https_proxy", "no_proxy");

    public static void run(List<String> command, File workDir, Map<String, String> env, Consumer<String> output,
                           long timeoutMinutes) throws IOException, InterruptedException {
        String commandString = String.join(" ", command);
        log.info("Executando: {} em {}", commandString, workDir.getAbsolutePath());

        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(workDir);
        pb.redirectErrorStream(true);
        // Ambiente limpo: o processo filho (Terraform) só recebe o necessário, nunca os segredos do serviço
        // (JWT, banco...). As credenciais que ele precisa vêm em env.
        Map<String, String> childEnv = pb.environment();
        childEnv.clear();
        for (String name : INHERITED_ENV) {
            String value = System.getenv(name);
            if (value != null) childEnv.put(name, value);
        }
        childEnv.putAll(env);

        Process process = pb.start();

        // Vigia: mata o processo se passar do tempo limite (a leitura abaixo bloqueia até o fim)
        AtomicBoolean timedOut = new AtomicBoolean(false);
        Thread watchdog = Thread.ofVirtual().start(() -> {
            try {
                if (!process.waitFor(timeoutMinutes, TimeUnit.MINUTES)) {
                    timedOut.set(true);
                    process.destroyForcibly();
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        });

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.accept(line);
            }
        } finally {
            process.waitFor();
            watchdog.interrupt();
        }

        if (timedOut.get()) {
            throw new IllegalStateException("Tempo limite excedido (" + timeoutMinutes + " min): " + commandString);
        }

        int exitCode = process.exitValue();
        if (exitCode != 0) {
            throw new IllegalStateException("Comando falhou: " + commandString + " (código de saída " + exitCode + ")");
        }
    }
}
