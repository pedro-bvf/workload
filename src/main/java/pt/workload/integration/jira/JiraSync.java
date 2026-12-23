package pt.workload.integration.jira;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import pt.workload.integration.sync.SyncStore;

import java.io.IOException;
import java.util.*;

public final class JiraSync {
    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;
    private final JiraClient client;
    private final SyncStore store;
    private final Set<String> retained;

    public JiraSync(JiraClient client, SyncStore store, String sprint, String effort) {
        this.client = client;
        this.store = store;
        retained = Set.of("created", "duedate", "timeoriginalestimate", "timespent", "labels", sprint, effort);
    }

    public List<JsonNode> collect(String query) throws IOException, InterruptedException {
        var snapshots = new ArrayList<JsonNode>();
        if (store == null) {
            fetch(query, snapshots);
            return snapshots;
        }
        var pending = new ArrayList<String>();
        for (var entry : search(query, true).entrySet()) {
            String key = entry.getKey();
            String version = entry.getValue().at("/fields/updated").asText("");
            var saved = store.find(key, version);
            if (saved != null) snapshots.add(((com.fasterxml.jackson.databind.node.ObjectNode) saved).put("key", key));
            else pending.add(key);
        }
        for (int i = 0; i < pending.size(); i += 50) {
            var keys = pending.subList(i, Math.min(i + 50, pending.size()));
            int before = snapshots.size();
            fetch("key in (" + String.join(",", keys) + ") ORDER BY key", snapshots);
            if (snapshots.size() - before != keys.size()) {
                throw new IOException("A lista de tarefas mudou durante a sincronização. Repete a consulta.");
            }
        }
        return snapshots;
    }

    private Map<String, JsonNode> search(String query, boolean indexOnly) throws IOException, InterruptedException {
        var issues = new LinkedHashMap<String, JsonNode>();
        var tokens = new HashSet<String>();
        String token = "";
        do {
            if (!tokens.add(token)) throw new IOException("Página Jira repetida");
            var page = client.search(query, token, indexOnly);
            if (!page.path("issues").isArray()) throw new IOException("Lista de tarefas inválida");
            for (var issue : page.get("issues")) {
                String key = issue.path("key").asText();
                if (!key.matches("[A-Z][A-Z0-9_]*-[0-9]+")) throw new IOException("Chave Jira inválida");
                var item = JSON.objectNode();
                item.set("fields", issue.path("fields"));
                item.set("names", page.path("names"));
                issues.putIfAbsent(key, item);
            }
            token = page.path("nextPageToken").asText("");
            if (token.isBlank() && !page.path("isLast").asBoolean(true)) throw new IOException("Pesquisa Jira incompleta");
        } while (!token.isBlank());
        return issues;
    }

    private void fetch(String query, List<JsonNode> snapshots) throws IOException, InterruptedException {
        for (var entry : search(query, false).entrySet()) {
            var fields = entry.getValue().get("fields");
            if (!fields.hasNonNull("created") || !fields.hasNonNull("status") || !fields.has("assignee")) {
                throw new IOException("Faltam campos para reconstruir o histórico Jira");
            }
            var snapshot = JSON.objectNode();
            snapshot.set("names", entry.getValue().path("names"));
            var data = snapshot.putObject("fields");
            fields.forEachEntry((id, value) -> {
                if (retained.contains(id)) data.set(id, value);
                else if (id.equals("assignee")) data.putObject(id).set("accountId", value.path("accountId"));
                else if (Set.of("status", "issuetype", "priority").contains(id)) data.putObject(id).set("name", value.path("name"));
                else if (filled(value)) data.put(id, true);
                else data.putNull(id);
            });
            var changes = snapshot.putArray("history");
            for (var event : client.history(entry.getKey())) {
                var items = JSON.arrayNode();
                for (var change : event.path("items")) {
                    String id = change.path("fieldId").asText(change.path("field").asText());
                    if (Set.of("assignee", "status", "duedate").contains(id)) {
                        String field = id.equals("status") ? "fromString" : "from";
                        items.addObject().put("fieldId", id).set(field, change.path(field));
                    }
                }
                if (!items.isEmpty()) changes.addObject().put("created", event.path("created").asText()).set("items", items);
            }
            if (store != null) store.save(entry.getKey(), fields.path("updated").asText(""), snapshot);
            snapshots.add(snapshot.put("key", entry.getKey()));
        }
    }

    public static boolean filled(JsonNode value) {
        if (value.isNull() || value.isMissingNode()) return false;
        if (value.isTextual()) return !value.asText().isBlank();
        if (value.isContainerNode()) {
            for (var child : value) if (filled(child)) return true;
            return false;
        }
        return true;
    }
}
