package pt.workload.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import pt.workload.config.HttpProperties;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Component
@Profile("poc")
@EnableConfigurationProperties(HttpProperties.class)
public class JsonHttpClient {
    private final ObjectMapper mapper;
    private final HttpClient client;
    private final Duration requestTimeout;

    public JsonHttpClient(ObjectMapper mapper, HttpProperties properties) {
        this.mapper = mapper;
        this.client = HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build();
        this.requestTimeout = properties.requestTimeout();
    }

    public JsonNode get(HttpRequest.Builder request, String required)
            throws IOException, InterruptedException {
        var node = fetch(request);
        if (!node.hasNonNull(required)) throw new IOException("resposta inesperada");
        return node;
    }

    public JsonNode getArray(HttpRequest.Builder request) throws IOException, InterruptedException {
        var node = fetch(request);
        if (!node.isArray()) throw new IOException("lista inesperada");
        return node;
    }

    private JsonNode fetch(HttpRequest.Builder request) throws IOException, InterruptedException {
        var response = client.send(request.timeout(requestTimeout)
                .setHeader("Accept", "application/json").GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
        JsonNode node;
        try {
            node = mapper.readTree(response.body());
        } catch (IOException e) {
            throw new IOException("resposta inválida");
        }
        if (node == null) throw new IOException("resposta inesperada");
        return node;
    }
}
