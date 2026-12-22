package pt.workload.integration.gitlab;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import pt.workload.config.GitLabProperties;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("poc")
@EnabledIfSystemProperty(named = "workload.poc", matches = "gitlab")
class GitLabIntegrationTest {
    @Test
    void readsAccountAndConfiguredMergeRequest(@Autowired GitLabService gitlab,
                                               @Autowired GitLabProperties properties,
                                               @Value("${jira.issue-key}") String issueKey) throws Exception {
        assertFalse(properties.token().value().isBlank(), "Falta GITLAB_TOKEN");

        var user = gitlab.currentUser();
        assertTrue(user.id() > 0);
        var mr = gitlab.mergeRequest(properties.project(), properties.mergeRequestId(), user.id(), issueKey);
        assertEquals(properties.mergeRequestId(), mr.iid());

        System.out.printf("!%s · %s · autor é a conta ligada: %s · criação %s · merge %s%n",
                mr.iid(), mr.state(), mr.authoredByAccount() ? "sim" : "não", mr.created(), mr.merged());
        System.out.printf("Referência a %s no MR: %s%n", issueKey, mr.referencesIssue() ? "sim" : "não");
    }
}
