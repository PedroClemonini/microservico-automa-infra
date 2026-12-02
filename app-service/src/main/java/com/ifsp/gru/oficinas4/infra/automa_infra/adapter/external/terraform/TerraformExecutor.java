package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.terraform;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Executa a CLI do Terraform. Os segredos chegam apenas pelo {@code env} de cada chamada,
 * nunca por arquivo nem pelas variáveis de ambiente globais do processo Java.
 */
@Slf4j
@Component
public class TerraformExecutor {

    private final long timeoutMinutes;

    public TerraformExecutor(@Value("${terraform.timeout-minutes:30}") long timeoutMinutes) {
        this.timeoutMinutes = timeoutMinutes;
    }

    public void init(File workDir, Map<String, String> env, Consumer<String> output) throws IOException, InterruptedException {
        run(List.of("terraform", "init", "-input=false", "-no-color"), workDir, env, output);
    }

    public void apply(File workDir, Map<String, String> env, Consumer<String> output) throws IOException, InterruptedException {
        run(List.of("terraform", "apply", "-auto-approve", "-input=false", "-no-color"), workDir, env, output);
    }

    public void destroy(File workDir, Map<String, String> env, Consumer<String> output) throws IOException, InterruptedException {
        run(List.of("terraform", "destroy", "-auto-approve", "-input=false", "-no-color"), workDir, env, output);
    }

    public String outputJson(File workDir, Map<String, String> env) throws IOException, InterruptedException {
        List<String> lines = new ArrayList<>();
        run(List.of("terraform", "output", "-json", "-no-color"), workDir, env, lines::add);
        return String.join(System.lineSeparator(), lines);
    }

    /**
     * Roda o comando entregando cada linha de saída (stdout + stderr) ao {@code output} em tempo real.
     */
    private void run(List<String> command, File workDir, Map<String, String> env, Consumer<String> output)
            throws IOException, InterruptedException {
        String commandString = String.join(" ", command);
        log.info("Executando: {} em {}", commandString, workDir.getAbsolutePath());

        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(workDir);
        pb.redirectErrorStream(true);
        pb.environment().put("TF_IN_AUTOMATION", "1");
        pb.environment().putAll(env);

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
