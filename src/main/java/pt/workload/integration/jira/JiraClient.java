package pt.workload.integration.jira;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import pt.workload.config.JiraProperties;
import pt.workload.integration.JsonHttpClient;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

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

    public JsonNode usersByEmail(String email) throws IOException, InterruptedException {
        return http.getArray(request("user/search?query=" + URLEncoder.encode(email, StandardCharsets.UTF_8)));
    }

    public JsonNode issue(String key) throws IOException, InterruptedException {
        validateKey(key);
        return get("issue/" + key + "?expand=names", "key");
    }

    public JsonNode search(String jql, String token) throws IOException, InterruptedException {
        return search(jql, token, false);
    }

    public JsonNode search(String jql, String token, boolean indexOnly) throws IOException, InterruptedException {
        String fields = indexOnly ? "updated" : "*all,-comment,-description,-attachment,-worklog";
        String path = "search/jql?maxResults=50&expand=names&fields=" + fields
                + "&jql=" + URLEncoder.encode(jql, StandardCharsets.UTF_8);
        if (!token.isBlank()) path += "&nextPageToken=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
        return get(path, "issues");
    }

    public List<JsonNode> history(String key) throws IOException, InterruptedException {
        validateKey(key);
        var changes = new ArrayList<JsonNode>();
        while (true) {
            var page = get("issue/" + key + "/changelog?startAt=" + changes.size() + "&maxResults=100", "values");
            var values = page.get("values");
            if (!values.isArray() || page.path("startAt").asInt(changes.size()) != changes.size()) {
                throw new IOException("Página de histórico inválida");
            }
            values.forEach(changes::add);
            if (page.path("isLast").asBoolean() || changes.size() == page.path("total").asInt(-1)) return changes;
            if (values.isEmpty()) throw new IOException("Histórico incompleto");
        }
    }

    private static void validateKey(String key) {
        if (!key.matches("[A-Z][A-Z0-9_]*-[0-9]+")) throw new IllegalArgumentException("Chave Jira inválida");
    }

    private JsonNode get(String path, String required) throws IOException, InterruptedException {
        return http.get(request(path), required);
    }

    private HttpRequest.Builder request(String path) throws IOException {
        String cloud = properties.cloudId();
        if (!cloud.matches("[a-zA-Z0-9-]+")) throw new IOException("JIRA_CLOUD_ID inválido");
        String credentials = properties.email() + ":" + properties.token().value();
        String authorization = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        URI uri = URI.create(properties.baseUrl().replace("{cloudId}", cloud) + path);
        return HttpRequest.newBuilder(uri).header("Authorization", "Basic " + authorization);
    }
}
