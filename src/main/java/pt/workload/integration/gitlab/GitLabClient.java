package pt.workload.integration.gitlab;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import pt.workload.config.GitLabProperties;
import pt.workload.integration.JsonHttpClient;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;

@Component
@Profile("poc")
@EnableConfigurationProperties(GitLabProperties.class)
public class GitLabClient {
    private final JsonHttpClient http;
    private final GitLabProperties properties;

    public GitLabClient(JsonHttpClient http, GitLabProperties properties) {
        this.http = http;
        this.properties = properties;
    }

    public JsonNode currentUser() throws IOException, InterruptedException {
        return get("user", "id");
    }

    public JsonNode mergeRequest(String project, int iid) throws IOException, InterruptedException {
        String encoded = URLEncoder.encode(project, StandardCharsets.UTF_8);
        return get("projects/" + encoded + "/merge_requests/" + iid, "iid");
    }

    private JsonNode get(String path, String required) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(properties.baseUrl() + path))
                .header("PRIVATE-TOKEN", properties.token().value());
        return http.get(request, required);
    }
}
