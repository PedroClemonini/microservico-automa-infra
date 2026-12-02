package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.terraform;

import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.process.CommandRunner;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    private void run(List<String> command, File workDir, Map<String, String> env, Consumer<String> output)
            throws IOException, InterruptedException {
        Map<String, String> fullEnv = new HashMap<>(env);
        fullEnv.put("TF_IN_AUTOMATION", "1");
        CommandRunner.run(command, workDir, fullEnv, output, timeoutMinutes);
    }
}
