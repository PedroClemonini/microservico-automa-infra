package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.terraform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.ProvisioningPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class TerraformDeploymentService implements ProvisioningPort {

    private static final String MASK = "******";

    private final TerraformContentGenerator contentGenerator;
    private final TerraformDirectoryManager directoryManager;
    private final TerraformExecutor executor;
    private final ProxmoxApiConfig proxmoxConfig;
    private final ObjectMapper objectMapper;

    @Override
    public ProvisioningResult provision(Application application, Consumer<String> logSink) {
        if (application.getId() == null) {
            throw new BusinessException("A Aplicação deve ser salva e possuir um ID antes do deploy.");
        }
        Consumer<String> output = masked(application, logSink);
        log.info("Iniciando provisionamento Terraform para a aplicação ID: {}", application.getId());

        try {
            File workDir = directoryManager.getOrCreateWorkDir(application.getId());
            writeConfiguration(workDir, application);

            Map<String, String> env = terraformEnvironment();
            executor.init(workDir, env, output);
            // "Creation complete" da VM = criada agora (nova ou recriada, ex.: troca de SO)
            java.util.concurrent.atomic.AtomicBoolean vmCreated = new java.util.concurrent.atomic.AtomicBoolean(false);
            executor.apply(workDir, env, line -> {
                if (line.contains("proxmox_virtual_environment_vm.ubuntu_vm2: Creation complete")) {
                    vmCreated.set(true);
                }
                output.accept(line);
            });

            String outputJson = executor.outputJson(workDir, env);
            String publicIp = extractPublicIpFromOutput(outputJson);
            Integer vmId = extractVmIdFromOutput(outputJson);
            log.info("Provisionamento da aplicação {} concluído. VMID: {} IP: {}", application.getId(), vmId, publicIp);
            return new ProvisioningResult(publicIp, vmId, vmCreated.get());

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProvisioningFailureException("Provisionamento interrompido.", e);
        } catch (Exception e) {
            log.error("Erro durante o provisionamento da aplicação {}: {}", application.getId(), e.getMessage(), e);
            throw new ProvisioningFailureException("Falha ao executar o Terraform: " + mask(application, e.getMessage()), e);
        }
    }

    @Override
    public void deprovision(Application application, Consumer<String> logSink) {
        Consumer<String> output = masked(application, logSink);
        Optional<File> workDir = directoryManager.findWorkDirWithState(application.getId());

        if (workDir.isEmpty()) {
            output.accept("Nenhum estado do Terraform encontrado para esta aplicação: nada a destruir.");
            output.accept("Se uma VM foi criada antes de o estado ficar em volume persistente, remova-a manualmente no Proxmox.");
            log.warn("Destroy da aplicação {} sem terraform.tfstate.", application.getId());
            return;
        }

        try {
            File dir = workDir.get();
            // Regera o main.tf para usar a versão atual (ex.: após rotação de credenciais). O cloud-init fica como
            // está: o destroy não depende dele (nem do ansible-service, que gera a chave que vai nele).
            writeMainTf(dir, application);

            Map<String, String> env = terraformEnvironment();
            executor.init(dir, env, output);
            executor.destroy(dir, env, output);

            directoryManager.deleteWorkDir(dir);
            log.info("Infraestrutura da aplicação {} destruída.", application.getId());

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProvisioningFailureException("Destroy interrompido.", e);
        } catch (Exception e) {
            log.error("Erro ao destruir a infraestrutura da aplicação {}: {}", application.getId(), e.getMessage(), e);
            throw new ProvisioningFailureException("Falha ao executar o terraform destroy: " + mask(application, e.getMessage()), e);
        }
    }

    private void writeMainTf(File workDir, Application application) throws java.io.IOException {
        if (!new File(workDir, TerraformContentGenerator.CLOUD_INIT_FILE).exists()) {
            directoryManager.writeFile(workDir, TerraformContentGenerator.CLOUD_INIT_FILE, "#cloud-config\n");
        }
        directoryManager.writeFile(workDir, "main.tf", contentGenerator.generateMainTfContent(application));
    }

    private void writeConfiguration(File workDir, Application application) throws java.io.IOException {
        directoryManager.writeFile(workDir, TerraformContentGenerator.CLOUD_INIT_FILE,
                contentGenerator.generateCloudConfigYaml(application));
        directoryManager.writeFile(workDir, "main.tf", contentGenerator.generateMainTfContent(application));
    }

    /**
     * Credenciais do provider bpg/proxmox, injetadas apenas no processo do Terraform.
     */
    private Map<String, String> terraformEnvironment() {
        Map<String, String> env = new HashMap<>();
        env.put("PROXMOX_VE_ENDPOINT", proxmoxConfig.getEndpoint());
        env.put("PROXMOX_VE_API_TOKEN", proxmoxConfig.getApiToken());
        env.put("PROXMOX_VE_INSECURE", String.valueOf(proxmoxConfig.isInsecure()));
        env.put("PROXMOX_VE_SSH_USERNAME", proxmoxConfig.getSshUsername());
        env.put("PROXMOX_VE_SSH_PASSWORD", proxmoxConfig.getSshPassword());
        env.put("TF_PLUGIN_CACHE_DIR", directoryManager.getPluginCacheDir().getAbsolutePath());
        env.values().removeIf(v -> v == null);
        return env;
    }

    /** Envolve o destino do log trocando qualquer segredo conhecido por "******". */
    private Consumer<String> masked(Application application, Consumer<String> sink) {
        return line -> sink.accept(mask(application, line));
    }

    private String mask(Application application, String text) {
        if (text == null) {
            return null;
        }
        String result = text;
        for (String secret : Stream.of(application.getSshPassword(), proxmoxConfig.getApiToken(), proxmoxConfig.getSshPassword())
                .filter(s -> s != null && s.length() >= 4)
                .toList()) {
            result = result.replace(secret, MASK);
        }
        return result;
    }

    private Integer extractVmIdFromOutput(String outputJson) {
        try {
            JsonNode node = objectMapper.readTree(outputJson).path("vm_id").path("value");
            return node.canConvertToInt() && node.asInt() > 0 ? node.asInt() : null;
        } catch (Exception e) {
            log.warn("Não foi possível ler o vm_id do output do Terraform: {}", e.getMessage());
            return null;
        }
    }

    private String extractPublicIpFromOutput(String outputJson) {
        try {
            JsonNode ipAddressesNode = objectMapper.readTree(outputJson).path("vm_ip_addresses").path("value");
            if (ipAddressesNode.isArray()) {
                for (JsonNode outerArray : ipAddressesNode) {
                    if (outerArray.isArray()) {
                        for (JsonNode innerElement : outerArray) {
                            String ip = innerElement.asText();
                            if (ip != null && !ip.isBlank() && !ip.startsWith("127.")) {
                                return ip;
                            }
                        }
                    }
                }
            }
            return null;
        } catch (Exception e) {
            log.error("Falha ao analisar o output JSON do Terraform: {}", e.getMessage(), e);
            return null;
        }
    }

    public static class ProvisioningFailureException extends RuntimeException {
        public ProvisioningFailureException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
