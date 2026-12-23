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
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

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

    public JsonNode usersByUsername(String username) throws IOException, InterruptedException {
        return http.getArray(request("users?username=" + URLEncoder.encode(username, StandardCharsets.UTF_8)));
    }

    public JsonNode mergeRequest(String project, int iid) throws IOException, InterruptedException {
        String encoded = URLEncoder.encode(project, StandardCharsets.UTF_8);
        return get("projects/" + encoded + "/merge_requests/" + iid, "iid");
    }

    public List<JsonNode> authoredRequests(long authorId, Instant start, Instant end) throws IOException, InterruptedException {
        String path = "merge_requests?scope=all&author_id=" + authorId + "&created_before=" + end;
        var requests = pages(path + "&updated_after=" + start);
        // Include requests still open even if untouched since before the quarter.
        requests.addAll(pages(path + "&state=opened"));
        return requests;
    }

    public List<JsonNode> projectRequests(String project, Instant start, Instant end)
            throws IOException, InterruptedException {
        return pages("projects/" + URLEncoder.encode(project, StandardCharsets.UTF_8)
                + "/merge_requests?scope=all&created_before=" + end + "&updated_after=" + start);
    }

    public List<JsonNode> stateEvents(long project, int iid) throws IOException, InterruptedException {
        return pages("projects/" + project + "/merge_requests/" + iid + "/resource_state_events");
    }

    public List<JsonNode> notes(long project, int iid) throws IOException, InterruptedException {
        return pages("projects/" + project + "/merge_requests/" + iid + "/notes");
    }

    public JsonNode approvals(long project, int iid) throws IOException, InterruptedException {
        return get("projects/" + project + "/merge_requests/" + iid + "/approvals", "approved_by")
                .get("approved_by");
    }

    private List<JsonNode> pages(String path) throws IOException, InterruptedException {
        var items = new ArrayList<JsonNode>();
        String prefix = path + (path.contains("?") ? "&" : "?") + "per_page=100&page=";
        for (int page = 1; ; page++) {
            var batch = http.getArray(request(prefix + page));
            batch.forEach(items::add);
            if (batch.size() < 100) return items;
        }
    }

    private JsonNode get(String path, String required) throws IOException, InterruptedException {
        return http.get(request(path), required);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(properties.baseUrl() + path))
                .header("PRIVATE-TOKEN", properties.token().value());
    }
}
