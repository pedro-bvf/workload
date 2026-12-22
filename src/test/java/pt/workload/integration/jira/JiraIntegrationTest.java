package pt.workload.integration.jira;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import pt.workload.config.JiraProperties;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("poc")
@EnabledIfSystemProperty(named = "workload.poc", matches = "jira")
class JiraIntegrationTest {
    @Test
    void readsAccountAndConfiguredIssue(@Autowired JiraService jira, @Autowired JiraProperties properties)
            throws Exception {
        assertFalse(properties.email().isBlank(), "Falta JIRA_EMAIL");
        assertFalse(properties.token().value().isBlank(), "Falta JIRA_TOKEN");
        assertFalse(properties.cloudId().isBlank(), "Falta JIRA_CLOUD_ID");

        var accountId = jira.currentAccountId();
        assertFalse(accountId.isBlank());
        var issue = jira.issue(properties.issueKey(), accountId);
        assertEquals(properties.issueKey(), issue.key());

        System.out.printf("%s · %s · responsável é a conta ligada: %s%n",
                issue.key(), issue.status(), issue.assignedToAccount() ? "sim" : "não");
        issue.fields().forEach((key, value) -> System.out.printf("  %s = %s%n", key, value));
        issue.customFields().forEach(field -> System.out.printf("  %s · %s · %s%n",
                field.key(), field.name(), field.type()));
    }
}
