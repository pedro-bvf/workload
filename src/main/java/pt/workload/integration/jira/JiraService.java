package pt.workload.integration.jira;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import pt.workload.integration.jira.model.JiraCustomField;
import pt.workload.integration.jira.model.JiraIssue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;

@Service
@Profile("poc")
public class JiraService {
    private static final List<String> FIELDS = List.of("duedate", "resolutiondate", "timeoriginalestimate", "timespent");
    private final JiraClient client;

    public JiraService(JiraClient client) {
        this.client = client;
    }

    public String currentAccountId() throws IOException, InterruptedException {
        return client.currentUser().get("accountId").asText();
    }

    public JiraIssue issue(String key, String accountId) throws IOException, InterruptedException {
        var issue = client.issue(key);
        var fields = issue.path("fields");
        var values = new LinkedHashMap<String, String>();
        for (String field : FIELDS) {
            values.put(field, fields.path(field).asText("sem valor"));
        }
        var customFields = new ArrayList<JiraCustomField>();
        issue.path("names").forEachEntry((id, name) -> {
            if (id.startsWith("customfield_") && fields.has(id)) {
                customFields.add(new JiraCustomField(id, name.asText(), fields.get(id).getNodeType().name()));
            }
        });
        return new JiraIssue(issue.get("key").asText(), fields.at("/status/name").asText("—"),
                accountId.equals(fields.at("/assignee/accountId").asText(null)),
                Collections.unmodifiableMap(values), List.copyOf(customFields));
    }
}
