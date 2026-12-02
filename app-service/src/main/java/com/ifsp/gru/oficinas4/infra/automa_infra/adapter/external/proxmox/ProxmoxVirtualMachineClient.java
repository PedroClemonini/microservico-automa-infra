package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.proxmox;

import com.fasterxml.jackson.databind.JsonNode;
import com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.terraform.ProxmoxApiConfig;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.VirtualMachine;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.virtualMachine.VirtualMachinePort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.ExternalServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Lê as VMs pela API REST do Proxmox com o mesmo token usado pelo Terraform (somente leitura).
 * O Proxmox só devolve as VMs em que o token tem VM.Audit.
 */
@Slf4j
@Component
public class ProxmoxVirtualMachineClient implements VirtualMachinePort {

    private final ProxmoxApiConfig config;
    private final RestClient restClient;

    public ProxmoxVirtualMachineClient(ProxmoxApiConfig config) {
        this.config = config;
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory(config.isInsecure()))
                .build();
    }

    @Override
    public List<VirtualMachine> listAll() {
        JsonNode body = call("listar as VMs", () -> restClient.get()
                .uri(baseUrl() + "/cluster/resources?type=vm")
                .header(HttpHeaders.AUTHORIZATION, authorization())
                .retrieve()
                .body(JsonNode.class));

        List<VirtualMachine> vms = new ArrayList<>();
        if (body == null || !body.path("data").isArray()) {
            return vms;
        }
        for (JsonNode n : body.path("data")) {
            if (!"qemu".equals(n.path("type").asText())) {
                continue;
            }
            vms.add(new VirtualMachine(
                    n.path("vmid").asInt(),
                    n.path("name").asText(null),
                    n.path("node").asText(null),
                    n.path("status").asText("unknown"),
                    n.path("template").asInt(0) == 1,
                    n.path("maxcpu").asInt(0),
                    n.path("cpu").asDouble(0),
                    n.path("mem").asLong(0),
                    n.path("maxmem").asLong(0),
                    n.path("maxdisk").asLong(0),
                    n.path("uptime").asLong(0),
                    parseTags(n.path("tags").asText(""))
            ));
        }
        return vms;
    }

    @Override
    public void start(String node, int vmid) {
        power(node, vmid, "start", "ligar a VM", java.util.Map.of());
    }

    @Override
    public void shutdown(String node, int vmid) {
        // Desligamento gracioso; após 120 s o Proxmox força o stop (forceStop=1)
        power(node, vmid, "shutdown", "desligar a VM", java.util.Map.of("timeout", "120", "forceStop", "1"));
    }

    private void power(String node, int vmid, String command, String action, java.util.Map<String, String> params) {
        if (node == null || !node.matches("[A-Za-z0-9][A-Za-z0-9.-]{0,62}")) {
            throw new ExternalServiceException("Nó do Proxmox inválido para a VM " + vmid + ".");
        }
        org.springframework.util.LinkedMultiValueMap<String, String> form = new org.springframework.util.LinkedMultiValueMap<>();
        params.forEach(form::add);
        call(action, () -> restClient.post()
                .uri(baseUrl() + "/nodes/{node}/qemu/{vmid}/status/{command}", node, vmid, command)
                .header(HttpHeaders.AUTHORIZATION, authorization())
                .contentType(org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class));
        log.info("Proxmox: {} solicitado para a VM {} no nó {}", command, vmid, node);
    }

    private String authorization() {
        String token = config.getApiToken();
        if (token == null || token.isBlank() || config.getEndpoint() == null || config.getEndpoint().isBlank()) {
            throw new ExternalServiceException("A conexão com o Proxmox não está configurada (PROXMOX_API_ENDPOINT / PROXMOX_API_TOKEN).");
        }
        return "PVEAPIToken=" + token.trim();
    }

    /** Executa a chamada traduzindo erros HTTP/rede em mensagens sem detalhes internos (viram 502). */
    private <T> T call(String action, java.util.function.Supplier<T> request) {
        try {
            return request.get();
        } catch (HttpStatusCodeException e) {
            int status = e.getStatusCode().value();
            log.warn("Proxmox respondeu {} ao {}", status, action);
            if (status == 401) {
                throw new ExternalServiceException("O Proxmox recusou o token da API (401). Confira PROXMOX_API_TOKEN.");
            }
            if (status == 403) {
                throw new ExternalServiceException("O token do Proxmox não tem permissão para " + action
                        + " (listar exige VM.Audit; ligar/desligar exige VM.PowerMgmt).");
            }
            throw new ExternalServiceException("O Proxmox respondeu com erro " + status + " ao " + action + ".");
        } catch (RestClientException e) {
            log.warn("Falha ao acessar o Proxmox ({}): {}", action, e.getMessage());
            throw new ExternalServiceException("Não foi possível conectar ao Proxmox. Verifique se o endpoint está acessível.", e);
        }
    }

    /** Aceita o endpoint com ou sem "/api2/json" e barra final (o provider do Terraform usa sem). */
    private String baseUrl() {
        String url = config.getEndpoint().trim().replaceAll("/+$", "");
        if (url.endsWith("/api2/json")) {
            return url;
        }
        return url + "/api2/json";
    }

    /** O Proxmox separa tags por ";" (às vezes "," ou espaço). */
    static List<String> parseTags(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split("[;,\\s]+"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    /**
     * Com PROXMOX_API_INSECURE=true (certificado autoassinado, padrão do Proxmox), aceita o certificado
     * apenas nas conexões deste cliente: nada é alterado globalmente na JVM.
     */
    private static SimpleClientHttpRequestFactory requestFactory(boolean insecure) {
        SSLSocketFactory insecureSocketFactory = insecure ? trustAllSocketFactory() : null;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(HttpURLConnection connection, String httpMethod) throws IOException {
                super.prepareConnection(connection, httpMethod);
                if (insecureSocketFactory != null && connection instanceof HttpsURLConnection https) {
                    https.setSSLSocketFactory(insecureSocketFactory);
                    https.setHostnameVerifier((host, session) -> true);
                }
            }
        };
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(15));
        return factory;
    }

    private static SSLSocketFactory trustAllSocketFactory() {
        try {
            TrustManager[] trustAll = {new X509TrustManager() {
                @Override
                public void checkClientTrusted(X509Certificate[] chain, String authType) {
                }

                @Override
                public void checkServerTrusted(X509Certificate[] chain, String authType) {
                }

                @Override
                public X509Certificate[] getAcceptedIssuers() {
                    return new X509Certificate[0];
                }
            }};
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, trustAll, new SecureRandom());
            return context.getSocketFactory();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Não foi possível criar o contexto TLS do cliente Proxmox", e);
        }
    }
}
