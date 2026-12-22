package pt.workload.integration.jira;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import pt.workload.config.JiraProperties;
import pt.workload.integration.JsonHttpClient;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Component
@Profile("poc")
@EnableConfigurationProperties(JiraProperties.class)
public class JiraClient {
    private final JsonHttpClient http;
    private final JiraProperties properties;

    public JiraClient(JsonHttpClient http, JiraProperties properties) {
        this.http = http;
        this.properties = properties;
    }

    public JsonNode currentUser() throws IOException, InterruptedException {
        return get("myself", "accountId");
    }

    public JsonNode issue(String key) throws IOException, InterruptedException {
        if (!key.matches("[A-Z][A-Z0-9_]*-[0-9]+")) throw new IllegalArgumentException("Chave Jira inválida");
        return get("issue/" + key + "?expand=names", "key");
    }

    private JsonNode get(String path, String required) throws IOException, InterruptedException {
        String cloud = properties.cloudId();
        if (!cloud.matches("[a-zA-Z0-9-]+")) throw new IOException("JIRA_CLOUD_ID inválido");
        String credentials = properties.email() + ":" + properties.token().value();
        String authorization = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        URI uri = URI.create(properties.baseUrl().replace("{cloudId}", cloud) + path);
        return http.get(HttpRequest.newBuilder(uri).header("Authorization", "Basic " + authorization), required);
    }
}
