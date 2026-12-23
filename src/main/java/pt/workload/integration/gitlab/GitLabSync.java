package pt.workload.integration.gitlab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import pt.workload.integration.sync.SyncStore;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;
import java.util.TreeSet;

/** Stores only dates, identifiers and states. No comments, descriptions or credentials. */
public final class GitLabSync {
    private static final Pattern ISSUE = Pattern.compile("(?<![A-Z0-9])[A-Z][A-Z0-9]*-[0-9]+(?![A-Z0-9])");
    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;
    private final GitLabClient client;
    private final SyncStore store;

    public GitLabSync(GitLabClient client, SyncStore store) {
        this.client = client;
        this.store = store;
    }

    public JsonNode load(JsonNode mr, String kind) throws IOException, InterruptedException {
        long project = mr.path("project_id").asLong();
        int iid = mr.path("iid").asInt();
        if (project <= 0 || iid <= 0) throw new IllegalArgumentException("MR inválido");
        String key = project + "!" + iid + "/" + kind;
        String version = mr.path("updated_at").asText("");
        JsonNode data = store == null ? null : store.find(key, version);
        if (data == null) {
            data = switch (kind) {
                case "states" -> states(client.stateEvents(project, iid));
                case "notes" -> notes(client.notes(project, iid));
                case "approvals" -> approvals(client.approvals(project, iid));
                case "details" -> details(client.mergeRequest(Long.toString(project), iid));
                default -> throw new IllegalArgumentException("Recurso GitLab desconhecido");
            };
            if (store != null) store.save(key, version, data);
        }
        return data;
    }

    private static JsonNode states(List<JsonNode> events) {
        var result = JSON.arrayNode();
        for (var event : events) {
            result.addObject().put("created_at", event.path("created_at").asText())
                    .put("state", event.path("state").asText());
        }
        return result;
    }

    private static JsonNode notes(List<JsonNode> notes) {
        var result = JSON.arrayNode();
        for (var note : notes) {
            boolean system = note.path("system").asBoolean();
            if (system && !"approved this merge request".equalsIgnoreCase(note.path("body").asText())) continue;
            result.addObject().put("user", note.at("/author/id").asLong())
                    .put("approved", system).put("created_at", note.path("created_at").asText());
        }
        return result;
    }

    private static JsonNode approvals(JsonNode approvals) throws IOException {
        if (!approvals.isArray()) throw new IOException("Aprovações inválidas");
        var result = JSON.arrayNode();
        for (var approval : approvals) {
            result.addObject().put("user", approval.at("/user/id").asLong())
                    .put("approved_at", approval.path("approved_at").asText(null));
        }
        return result;
    }

    private static JsonNode details(JsonNode mr) {
        var data = JSON.objectNode();
        for (String field : List.of("project_id", "iid", "created_at", "closed_at", "merged_at", "state")) {
            if (mr.has(field)) data.set(field, mr.get(field));
        }
        data.putObject("author").put("id", mr.at("/author/id").asLong());
        data.putObject("references").put("full", mr.at("/references/full").asText());
        var references = data.putArray("jira_keys");
        issueKeys(mr).forEach(references::add);
        data.putObject("head_pipeline").put("status", mr.at("/head_pipeline/status")
                .asText(mr.at("/pipeline/status").asText(null)));
        return data;
    }

    static TreeSet<String> issueKeys(JsonNode mr) {
        var keys = new TreeSet<String>();
        mr.path("jira_keys").forEach(key -> keys.add(key.asText()));
        for (String field : List.of("title", "source_branch", "description")) {
            ISSUE.matcher(mr.path(field).asText()).results().forEach(match -> keys.add(match.group()));
        }
        return keys;
    }
}
