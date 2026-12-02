package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.terraform;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gera os arquivos do Terraform de uma aplicação.
 *
 * Regras de segurança:
 * - Nenhum dado do usuário é concatenado "cru" no HCL: todo texto passa por {@link #hclString(String)}.
 * - O cloud-init é gerado por um serializador YAML (SnakeYAML), não por concatenação.
 * - O cloud-init vai para um arquivo separado lido com file(), que NÃO interpreta ${...} nem heredoc,
 *   então comandos shell como "${HOME}" chegam intactos à VM.
 * - Credenciais do Proxmox não são escritas em disco: vão por variáveis de ambiente no momento da execução
 *   (ver {@link TerraformDeploymentService#terraformEnvironment()}).
 */
@Component
@RequiredArgsConstructor
public class TerraformContentGenerator {

    public static final String CLOUD_INIT_FILE = "cloud-init.yaml";

    private static final String CONNECTIVITY_CHECK =
            "echo 'Verificando conectividade...'; timeout 60s sh -c 'until ping -c 1 -W 1 8.8.8.8; do sleep 2; done'";

    private final ProxmoxApiConfig proxmoxConfig;

    public String generateCloudConfigYaml(Application application, List<List<String>> resourcesList) {
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("name", application.getSshUser());
        user.put("shell", "/bin/bash");
        user.put("sudo", "ALL=(ALL) NOPASSWD:ALL");
        user.put("lock_passwd", false);

        Map<String, Object> chpasswd = new LinkedHashMap<>();
        chpasswd.put("expire", false);
        chpasswd.put("list", application.getSshUser() + ":" + application.getSshPassword());

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("bootcmd", List.of(List.of("sh", "-c", CONNECTIVITY_CHECK)));
        root.put("package_update", true);
        root.put("package_upgrade", true);
        root.put("users", List.of("default", user));
        root.put("chpasswd", chpasswd);
        root.put("runcmd", collectCommands(resourcesList));

        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setIndent(2);
        options.setIndicatorIndent(2);
        options.setIndentWithIndicator(true);
        options.setSplitLines(false);
        options.setWidth(Integer.MAX_VALUE);

        return "#cloud-config\n" + new Yaml(options).dump(root);
    }

    public String generateMainTfContent(Application application) {
        String vmName = vmName(application);

        return """
            # ==== Terraform auto-generated file (não editar) ====
            # Credenciais do Proxmox são lidas das variáveis de ambiente PROXMOX_VE_*.
            terraform {
              required_providers {
                proxmox = {
                  source  = "bpg/proxmox"
                  version = "0.77.1"
                }
              }
            }

            provider "proxmox" {
              ssh {
                agent = true

                node {
                  name    = %s
                  address = %s
                }
              }
            }

            resource "proxmox_virtual_environment_file" "cloud_init_script" {
              content_type = "snippets"
              datastore_id = "local"
              node_name    = %s

              source_raw {
                file_name = %s
                data      = file("${path.module}/%s")
              }
            }

            resource "proxmox_virtual_environment_vm" "ubuntu_vm2" {
              node_name   = %s
              name        = %s
              description = %s
              tags        = ["terraform", "ubuntu", "api-created"]

              clone {
                vm_id = 9001
                full  = true
              }

              agent {
                enabled = true
              }

              cpu {
                cores = 4
                type  = "host"
              }

              memory {
                dedicated = 4096
              }

              network_device {
                bridge = "vxnet"
              }

              disk {
                interface    = "scsi0"
                size         = 20
                file_format  = "raw"
                datastore_id = "local-lvm"
              }

              operating_system {
                type = "l26"
              }

              initialization {
                ip_config {
                  ipv4 {
                    address = "dhcp"
                  }
                }

                dns {
                  servers = ["8.8.8.8", "8.8.4.4"]
                  domain  = "home"
                }

                user_data_file_id = proxmox_virtual_environment_file.cloud_init_script.id
              }

              depends_on = [proxmox_virtual_environment_file.cloud_init_script]
            }

            output "vm_ip_addresses" {
              description = "IP addresses of the created VM"
              value       = proxmox_virtual_environment_vm.ubuntu_vm2.ipv4_addresses
            }
            """.formatted(
                hclString(proxmoxConfig.getNodeName()),
                hclString(proxmoxConfig.getNodeAddress()),
                hclString(proxmoxConfig.getNodeName()),
                hclString("install-app-" + application.getId() + ".yaml"),
                CLOUD_INIT_FILE,
                hclString(proxmoxConfig.getNodeName()),
                hclString(vmName),
                hclString(application.getDescription())
        );
    }

    /**
     * Converte um texto qualquer em uma string HCL entre aspas, segura contra injeção:
     * escapa aspas, barras e quebras de linha e neutraliza as sequências de template ${ e %{.
     */
    static String hclString(String value) {
        if (value == null) {
            return "\"\"";
        }
        StringBuilder sb = new StringBuilder(value.length() + 2).append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '$' -> sb.append(i + 1 < value.length() && value.charAt(i + 1) == '{' ? "$$" : "$");
                case '%' -> sb.append(i + 1 < value.length() && value.charAt(i + 1) == '{' ? "%%" : "%");
                default -> {
                    if (!Character.isISOControl(c)) {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }

    /**
     * Nome de VM válido no Proxmox (formato DNS): minúsculas, dígitos e hífen, até 63 caracteres.
     */
    static String vmName(Application application) {
        String base = Normalizer.normalize(application.getName() == null ? "" : application.getName(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        String prefix = "app-" + application.getId();
        String name = base.isEmpty() ? prefix : prefix + "-" + base;
        if (name.length() > 63) {
            name = name.substring(0, 63).replaceAll("-+$", "");
        }
        return name;
    }

    private List<String> collectCommands(List<List<String>> resourcesList) {
        List<String> commands = new ArrayList<>();
        if (resourcesList != null) {
            for (List<String> cmdList : resourcesList) {
                for (String cmd : cmdList) {
                    if (cmd == null) {
                        continue;
                    }
                    String cleanCmd = cmd.trim();
                    if (cleanCmd.endsWith(",")) {
                        cleanCmd = cleanCmd.substring(0, cleanCmd.length() - 1).trim();
                    }
                    if (!cleanCmd.isEmpty()) {
                        commands.add(cleanCmd);
                    }
                }
            }
        }
        if (commands.isEmpty()) {
            commands.add("echo 'Nenhum comando adicional configurado'");
        }
        return commands;
    }
}
