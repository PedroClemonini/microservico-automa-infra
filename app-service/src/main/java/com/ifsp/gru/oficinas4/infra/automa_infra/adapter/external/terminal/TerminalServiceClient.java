package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.terminal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.TerminalAccessPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Cliente da API interna do terminal-service (bilhetes e chave da CA). */
@Slf4j
@Service
public class TerminalServiceClient implements TerminalAccessPort {

    private final ObjectMapper objectMapper;
    private final HttpClient http;
    private final String baseUrl;
    private final String token;

    public TerminalServiceClient(ObjectMapper objectMapper,
                                 @Value("${terminal.service-url}") String baseUrl,
                                 @Value("${terminal.service-token:}") String token) {
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.token = token;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).version(HttpClient.Version.HTTP_1_1).build();
    }

    private boolean enabled() {
        return token != null && !token.isBlank();
    }

    @Override
    public TerminalTicket openTicket(Application app, Long actorId, String actorLabel) {
        if (!enabled()) {
            throw new BusinessException("O terminal no navegador não está configurado (TERMINAL_SERVICE_TOKEN).");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("applicationId", app.getId());
        body.put("host", app.getIpAddress());
        body.put("user", app.getSshUser());
        body.put("actorId", actorId);
        body.put("actor", actorLabel);
        JsonNode response = send("POST", "/tickets", body);
        return new TerminalTicket(response.path("ticket").asText(), response.path("expiresIn").asInt(30));
    }

    @Override
    public Optional<String> caPublicKey() {
        if (!enabled()) return Optional.empty();
        try {
            String key = send("GET", "/ca", null).path("publicKey").asText("");
            return key.isBlank() ? Optional.empty() : Optional.of(key);
        } catch (RuntimeException e) {
            log.warn("CA do terminal indisponível; a VM não vai confiar no terminal nesta execução: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private JsonNode send(String method, String path, Object body) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + token);
        try {
            if (body == null) builder.method(method, HttpRequest.BodyPublishers.noBody());
            else builder.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode json = response.body() == null || response.body().isBlank()
                    ? objectMapper.createObjectNode() : objectMapper.readTree(response.body());
            if (response.statusCode() == 400) {
                throw new BusinessException("Terminal: " + json.path("error").asText("pedido inválido"));
            }
            if (response.statusCode() / 100 != 2) {
                throw new IllegalStateException("terminal-service respondeu " + response.statusCode() + ": "
                        + json.path("error").asText(response.body()));
            }
            return json;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Chamada ao terminal-service interrompida.", e);
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível falar com o terminal-service em " + baseUrl + ": " + e.getMessage(), e);
        }
    }
}
