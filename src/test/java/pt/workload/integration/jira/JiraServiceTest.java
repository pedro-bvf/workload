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

    @Test
    void selectsExactCorporateEmailWithOriginalCredentials() throws Exception {
        var http = responses(Map.of("https://jira.example.org/demo/rest/api/3/user/search?query=ana%40example.org", """
                [{"accountId":"other","emailAddress":"ana2@example.org"},
                 {"accountId":"target","emailAddress":"Ana@example.org"}]"""));
        assertEquals("target", new JiraService(new JiraClient(http, properties)).accountIdByEmail("ana@example.org"));
    }

    @Test
    void rejectsHiddenMissingOrAmbiguousAccounts() {
        for (String matches : new String[]{"[]", """
                [{"accountId":"hidden","displayName":"ana"}]""", """
                [{"accountId":"first","emailAddress":"ana@example.org"},
                 {"accountId":"second","emailAddress":"ana@example.org"}]"""}) {
            var http = responses(Map.of("https://jira.example.org/demo/rest/api/3/user/search?query=ana%40example.org", matches));
            var jira = new JiraService(new JiraClient(http, properties));
            assertThrows(IOException.class, () -> jira.accountIdByEmail("ana@example.org"));
        }
    }

    @Test
    void matchesAcrossDomainsAndRejectsConflictingAccounts() throws Exception {
        var data = new java.util.HashMap<String, String>();
        String prefix = "https://jira.example.org/demo/rest/api/3/user/search?query=ana%40example.";
        data.put(prefix + "org", "[]");
        data.put(prefix + "es", """
                [{"accountId":"second","emailAddress":"ana@example.es"}]""");
        var jira = new JiraService(new JiraClient(responses(data), properties));
        var domains = java.util.List.of("example.org", "example.es");
        assertEquals("second", jira.accountIdByUsername("ana", domains));
        data.put(prefix + "org", """
                [{"accountId":"first","emailAddress":"ana@example.org"}]""");
        assertThrows(IOException.class, () -> jira.accountIdByUsername("ana", domains));
    }
}
