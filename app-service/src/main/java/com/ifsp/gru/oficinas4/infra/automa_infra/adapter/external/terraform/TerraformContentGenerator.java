package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.terraform;

import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.GuestAccessKeyPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Hostnames;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.OperatingSystem;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.SshPublicKeys;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.VmSize;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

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
    private final ProxmoxTemplatesConfig templatesConfig;
    private final ProxmoxNetworkConfig networkConfig;
    private final GuestAccessKeyPort guestAccessKeys;

    /**
     * Cloud-init só faz o básico da VM (usuários, senha, hostname, guest agent). Os recursos NÃO entram aqui:
     * quem instala é o Ansible logo depois do Terraform, para que cada recurso tenha resultado próprio
     * (no cloud-init uma falha passava despercebida e o deploy terminava com sucesso).
     */
    public String generateCloudConfigYaml(Application application) {
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("name", application.getSshUser());
        user.put("shell", "/bin/bash");
        user.put("sudo", "ALL=(ALL) NOPASSWD:ALL");
        user.put("lock_passwd", false);
        // Os templates têm login SSH por senha desativado: o acesso é pelas chaves do usuário
        List<String> sshKeys = SshPublicKeys.parse(application.getSshPublicKeys());
        if (!sshKeys.isEmpty()) {
            user.put("ssh_authorized_keys", sshKeys);
        }

        // Formato atual do cloud-init (chpasswd.list foi descontinuado na 22.2)
        Map<String, Object> passwordEntry = new LinkedHashMap<>();
        passwordEntry.put("name", application.getSshUser());
        passwordEntry.put("password", application.getSshPassword());
        passwordEntry.put("type", "text");

        Map<String, Object> chpasswd = new LinkedHashMap<>();
        chpasswd.put("expire", false);
        chpasswd.put("users", List.of(passwordEntry));

        Map<String, Object> root = new LinkedHashMap<>();
        // Hostname do 1º boot. Sem preserve_hostname/manage_etc_hosts aqui: o user-data tem prioridade sobre
        // /etc/cloud/cloud.cfg.d, e o Ansible grava lá preserve_hostname=true ao trocar o hostname depois.
        root.put("hostname", Hostnames.effective(application));
        root.put("bootcmd", List.of(List.of("sh", "-c", CONNECTIVITY_CHECK)));
        root.put("package_update", true);
        // Sem package_upgrade: o upgrade completo atrasava o guest agent além do tempo que o provider espera pelo IP
        root.put("package_upgrade", false);
        // O provider espera o QEMU guest agent informar o IP da VM: garante o agent mesmo que o template não tenha
        root.put("packages", List.of("qemu-guest-agent"));
        // Usuário de serviço do sistema: o Ansible entra por ele (só com a chave de gerenciamento) para
        // aplicar mudanças depois da criação (hostname, usuário, chaves, novos recursos)
        Map<String, Object> service = new LinkedHashMap<>();
        service.put("name", GuestAccessKeyPort.SERVICE_USER);
        service.put("gecos", "Automa Infra (gerenciamento)");
        service.put("shell", "/bin/bash");
        service.put("sudo", "ALL=(ALL) NOPASSWD:ALL");
        service.put("lock_passwd", true);
        // Chave própria desta VM: a privada fica só no ansible-service
        service.put("ssh_authorized_keys", List.of(guestAccessKeys.publicKey(application.getId())));

        root.put("users", List.of("default", user, service));
        root.put("chpasswd", chpasswd);
        // sudo resolve o próprio nome (hostname já validado como rótulo DNS)
        List<String> runcmd = List.of(
                "sed -i '/^127\\.0\\.1\\.1[[:space:]]/d' /etc/hosts && echo '127.0.1.1 "
                        + Hostnames.effective(application) + "' >> /etc/hosts",
                "systemctl enable --now qemu-guest-agent");
        root.put("runcmd", runcmd);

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
        // Tamanho pedido na aplicação; mudar depois altera a VM existente no próximo apply (disco só cresce)
        VmSize size = application.vmSize();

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

            # Muda só quando a VM precisa ser recriada (template do SO). É o único momento em que o snippet
            # do cloud-init é renovado; depois da criação, mudanças dentro da VM são feitas pelo Ansible.
            resource "terraform_data" "vm_generation" {
              input = %d
            }

            resource "proxmox_virtual_environment_file" "cloud_init_script" {
              content_type = "snippets"
              datastore_id = "local"
              node_name    = %s

              source_raw {
                file_name = %s
                data      = file("${path.module}/%s")
              }

              # Snippet congelado após a criação: trocá-lo faria o Terraform RECRIAR a VM (perdendo os dados)
              lifecycle {
                ignore_changes       = [source_raw]
                replace_triggered_by = [terraform_data.vm_generation]
              }
            }

            resource "proxmox_virtual_environment_vm" "ubuntu_vm2" {
              node_name   = %s
              name        = %s
              description = %s
              tags        = ["terraform", %s, "api-created"]

              clone {
                vm_id = %d
                full  = true
              }

              agent {
                enabled = true
              }

              cpu {
                cores = %d
                type  = "host"
              }

              memory {
                dedicated = %d
              }

              network_device {
                bridge = %s%s
              }

              disk {
                interface    = "scsi0"
                size         = %d
                file_format  = "raw"
                datastore_id = "vms-2"
              }

              operating_system {
                type = "l26"
              }

              initialization {
                # Drive de cloud-init da VM; sem isto o provider usa "local-lvm"
                datastore_id = "vms-2"

                ip_config {
                  ipv4 {
                    address = "dhcp"
                  }
                }

                dns {
                  servers = ["1.1.1.1", "8.8.4.4"]
                  domain  = "home"
                }

                user_data_file_id = proxmox_virtual_environment_file.cloud_init_script.id
              }

              depends_on = [proxmox_virtual_environment_file.cloud_init_script]

              lifecycle {
                # network_device: mudar bridge/VLAN na configuração vale só para VMs novas; uma VM existente
                # não troca de rede (e de IP) num redeploy
                ignore_changes = [initialization[0].user_data_file_id, network_device]
              }
            }

            output "vm_id" {
              description = "VMID da VM no Proxmox"
              value       = proxmox_virtual_environment_vm.ubuntu_vm2.vm_id
            }

            output "vm_ip_addresses" {
              description = "IP addresses of the created VM"
              value       = proxmox_virtual_environment_vm.ubuntu_vm2.ipv4_addresses
            }
            """.formatted(
                hclString(proxmoxConfig.getNodeName()),
                hclString(proxmoxConfig.getNodeAddress()),
                templatesConfig.templateFor(application.getOperatingSystem()),
                hclString(proxmoxConfig.getNodeName()),
                hclString("install-app-" + application.getId() + ".yaml"),
                CLOUD_INIT_FILE,
                hclString(proxmoxConfig.getNodeName()),
                hclString(vmName),
                hclString(application.getDescription()),
                hclString(OperatingSystem.orDefault(application.getOperatingSystem()).name().toLowerCase()),
                templatesConfig.templateFor(application.getOperatingSystem()),
                size.cpuCores(),
                size.memoryMb(),
                hclString(networkConfig.getBridge()),
                networkConfig.getVlanId() > 0 ? "\n                vlan_id = " + networkConfig.getVlanId() : "",
                size.diskGb()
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

    static String vmName(Application application) {
        return Hostnames.vmName(application);
    }
}
