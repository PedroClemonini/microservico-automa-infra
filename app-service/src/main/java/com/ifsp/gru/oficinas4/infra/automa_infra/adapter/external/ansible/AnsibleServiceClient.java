package com.ifsp.gru.oficinas4.infra.automa_infra.adapter.external.ansible;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Application;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.Hostnames;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.domain.SshPublicKeys;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.GuestAccessKeyPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.GuestConfigurationPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.application.TerminalAccessPort;
import com.ifsp.gru.oficinas4.infra.automa_infra.core.port.resources.AnsibleTaskValidatorPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Cliente do ansible-service (microserviço que roda os playbooks, isolado deste serviço e dos seus segredos).
 * Só dados estruturados vão para lá; o playbook é montado e validado do lado de lá.
 */
@Slf4j
@Service
public class AnsibleServiceClient implements GuestConfigurationPort, GuestAccessKeyPort, AnsibleTaskValidatorPort {

    private static final String MASK = "******";

    private final ObjectMapper objectMapper;
    private final HttpClient http;
    private final String baseUrl;
    private final String token;
    private final long timeoutMinutes;
    private final TerminalAccessPort terminal;

    public AnsibleServiceClient(ObjectMapper objectMapper, TerminalAccessPort terminal,
                                @Value("${ansible.service-url}") String baseUrl,
                                @Value("${ansible.service-token:}") String token,
                                @Value("${ansible.timeout-minutes:30}") long timeoutMinutes) {
        this.objectMapper = objectMapper;
        this.terminal = terminal;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.token = token;
        this.timeoutMinutes = timeoutMinutes;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).version(HttpClient.Version.HTTP_1_1).build();
    }

    // --- chaves -------------------------------------------------------------------------------------------------

    @Override
    public String publicKey(Long applicationId) {
        JsonNode body = send("POST", "/keys/" + applicationId, Map.of(), Duration.ofSeconds(30));
        String key = body.path("publicKey").asText("");
        if (key.isBlank()) throw new IllegalStateException("ansible-service não devolveu a chave pública.");
        return key;
    }

    @Override
    public void delete(Long applicationId) {
        send("DELETE", "/keys/" + applicationId, null, Duration.ofSeconds(30));
    }

    // --- validação ----------------------------------------------------------------------------------------------

    @Override
    public List<String> validate(String tasksYaml) {
        JsonNode body = send("POST", "/validate", Map.of("tasks", tasksYaml == null ? "" : tasksYaml), Duration.ofSeconds(30));
        List<String> errors = new ArrayList<>();
        body.path("errors").forEach(e -> errors.add(e.asText()));
        if (!body.path("ok").asBoolean(false) && errors.isEmpty()) errors.add("Tarefas inválidas.");
        return errors;
    }

    // --- execução -----------------------------------------------------------------------------------------------

    @Override
    public Result configure(Application app, List<ResourceStep> pendingResources, Consumer<String> logSink) {
        Consumer<String> output = line -> logSink.accept(mask(app, line));
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("name", app.getSshUser());
        user.put("password", app.getSshPassword());
        user.put("authorizedKeys", SshPublicKeys.parse(app.getSshPublicKeys()));

        List<Map<String, Object>> resources = new ArrayList<>();
        for (ResourceStep step : pendingResources) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("id", step.linkId());
            r.put("name", step.name());
            r.put("kind", step.kind());
            if ("ANSIBLE".equals(step.kind())) r.put("tasks", step.ansibleTasks());
            else r.put("commands", step.commands());
            resources.add(r);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("applicationId", app.getId());
        body.put("host", app.getIpAddress());
        body.put("hostname", Hostnames.effective(app));
        body.put("user", user);
        body.put("resources", resources);
        body.put("timeoutMinutes", timeoutMinutes);
        // A VM passa a aceitar o terminal no navegador (certificados de curta duração da CA do terminal-service)
        body.put("trustedUserCaKeys", terminal.caPublicKey().map(List::of).orElse(List.of()));

        Map<Long, ResourceStep> byId = new HashMap<>();
        pendingResources.forEach(s -> byId.put(s.linkId(), s));
        List<StepResult> results = new ArrayList<>();
        String[] done = {null, null}; // ok?, erro

        HttpRequest request = request("/jobs", Duration.ofMinutes(timeoutMinutes + 5))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json(body)))
                .build();
        try {
            HttpResponse<Stream<String>> response = http.send(request, HttpResponse.BodyHandlers.ofLines());
            if (response.statusCode() != 200) {
                String text = String.join("\n", response.body().toList());
                throw new IllegalStateException("ansible-service recusou a execução (" + response.statusCode() + "): " + errorOf(text));
            }
            try (Stream<String> lines = response.body()) {
                lines.forEach(line -> {
                    if (line.isBlank()) return;
                    JsonNode ev;
                    try {
                        ev = objectMapper.readTree(line);
                    } catch (IOException e) {
                        return;
                    }
                    switch (ev.path("type").asText()) {
                        case "log" -> output.accept(ev.path("line").asText(""));
                        case "resource" -> {
                            ResourceStep step = byId.get(ev.path("id").asLong());
                            if (step == null) return;
                            boolean ok = ev.path("ok").asBoolean(false);
                            String out = ok ? null : mask(app, ev.path("output").asText(""));
                            results.add(new StepResult(step, ok, out));
                            output.accept("Recurso " + step.name() + ": " + (ok ? "aplicado" : "FALHOU"));
                        }
                        case "done" -> {
                            done[0] = String.valueOf(ev.path("ok").asBoolean(false));
                            done[1] = ev.path("error").asText(null);
                        }
                        default -> { }
                    }
                });
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Configuração interrompida.", e);
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível falar com o ansible-service em " + baseUrl + ": " + e.getMessage(), e);
        }

        if (done[0] == null) {
            throw new IllegalStateException("A conexão com o ansible-service caiu antes do fim da execução.");
        }
        // Configuração básica falhou: nenhum recurso chegou a rodar (ou ficou pela metade)
        if (!"true".equals(done[0]) && results.isEmpty()) {
            throw new IllegalStateException("Falha ao configurar a VM: " + mask(app, done[1]));
        }
        return new Result(results);
    }

    // --- HTTP ---------------------------------------------------------------------------------------------------

    private HttpRequest.Builder request(String path, Duration timeout) {
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("ANSIBLE_SERVICE_TOKEN não configurado no app-service.");
        }
        return HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(timeout).header("Authorization", "Bearer " + token);
    }

    private JsonNode send(String method, String path, Object body, Duration timeout) {
        HttpRequest.Builder builder = request(path, timeout);
        if (body == null) builder.method(method, HttpRequest.BodyPublishers.noBody());
        else builder.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(json(body)));
        try {
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new IllegalStateException("ansible-service respondeu " + response.statusCode() + ": " + errorOf(response.body()));
            }
            String text = response.body();
            return text == null || text.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(text);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Chamada ao ansible-service interrompida.", e);
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível falar com o ansible-service em " + baseUrl + ": " + e.getMessage(), e);
        }
    }

    private String json(Object body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private String errorOf(String text) {
        try {
            String error = objectMapper.readTree(text).path("error").asText("");
            return error.isBlank() ? text : error;
        } catch (IOException e) {
            return text;
        }
    }

    private static String mask(Application app, String text) {
        if (text == null) return null;
        String pw = app.getSshPassword();
        return pw != null && pw.length() >= 4 ? text.replace(pw, MASK) : text;
    }
}
