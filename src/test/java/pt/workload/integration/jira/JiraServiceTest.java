package pt.workload.integration.jira;

import org.junit.jupiter.api.Test;
import pt.workload.config.JiraProperties;
import pt.workload.config.Secret;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static pt.workload.integration.StubHttpClient.responses;

class JiraServiceTest {
    private final JiraProperties properties = properties("demo");

    private JiraProperties properties(String cloudId) {
        return new JiraProperties("https://jira.example.org/{cloudId}/rest/api/3/", cloudId,
                "demo@example.org", new Secret("test"), "TEST-1");
    }

    @Test
    void readsJiraAccountAndIssueFields() throws Exception {
        String base = "https://jira.example.org/demo/rest/api/3/";
        var http = responses(Map.of(
                base + "myself", "{\"accountId\":\"abc\"}",
                base + "issue/TEST-1?expand=names", """
                    {"key":"TEST-1","fields":{"status":{"name":"Done"},"assignee":{"accountId":"abc"},
                    "timespent":3600,"customfield_1":true},
                    "names":{"customfield_1":"Flag","customfield_2":"Absent","timespent":"Time"}}"""));
        var jira = new JiraService(new JiraClient(http, properties));
        var issue = jira.issue("TEST-1", jira.currentAccountId());
        assertTrue(issue.assignedToAccount());
        assertEquals("Done", issue.status());
        assertEquals("3600", issue.fields().get("timespent"));
        assertEquals("sem valor", issue.fields().get("duedate"));
        assertEquals(1, issue.customFields().size());
        assertEquals("Flag", issue.customFields().getFirst().name());
        assertEquals("BOOLEAN", issue.customFields().getFirst().type());
    }

    @Test
    void rejectsInvalidCloudBeforeRequest() {
        var invalid = properties("invalid/path");
        var jira = new JiraService(new JiraClient(responses(Map.of()), invalid));
        assertThrows(IOException.class, jira::currentAccountId);
    }
}
