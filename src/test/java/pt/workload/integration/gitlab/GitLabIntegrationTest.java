package pt.workload.integration.gitlab;

import pt.workload.integration.ReportPeriod;
import pt.workload.integration.Collaborators;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import pt.workload.config.SyncProperties;
import org.springframework.test.context.ActiveProfiles;
import pt.workload.config.GitLabProperties;
import pt.workload.integration.gitlab.model.GitLabUser;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("poc")
@EnableConfigurationProperties(SyncProperties.class)
@EnabledIfSystemProperty(named = "workload.poc", matches = "gitlab")
class GitLabIntegrationTest {
    @Autowired
    private GitLabClient client;

    @Value("${gitlab.report.start}")
    private String start;

    @Value("${workload.year}")
    private String year;

    @Value("${gitlab.report.zone}")
    private String zone;

    @Value("${gitlab.report.projects}")
    private String projects;

    @Value("${workload.user}")
    private String username;

    @Value("${gitlab.report.parallelism}")
    private int parallelism;

    @Value("${workload.users}")
    private String usernames;

    @Autowired
    private SyncProperties sync;

    @Test
    void reportsActivity(@Autowired GitLabService gitlab,
                                   @Autowired GitLabProperties properties,
                                   @Value("${jira.issue-key}") String issueKey) throws Exception {
        assertFalse(properties.token().value().isBlank(), "Falta GITLAB_TOKEN");

        var selected = Collaborators.select(username, usernames);
        var users = new ArrayList<GitLabUser>();
        var failures = new ArrayList<String>();
        var user = gitlab.currentUser();
        assertTrue(user.id() > 0);
        if (selected.isEmpty()) {
            users.add(user);
            var mr = gitlab.mergeRequest(properties.project(), properties.mergeRequestId(), user.id(), issueKey);
            assertEquals(properties.mergeRequestId(), mr.iid());

            System.out.printf("!%s · %s · autor é a conta ligada: %s · criação %s · merge %s%n",
                    mr.iid(), mr.state(), mr.authoredByAccount() ? "sim" : "não", mr.created(), mr.merged());
            System.out.printf("Referência a %s no MR: %s%n", issueKey, mr.referencesIssue() ? "sim" : "não");
        } else {
            for (String name : selected) {
                try {
                    users.add(gitlab.userByUsername(name));
                } catch (IOException e) {
                    if ("HTTP 429".equals(e.getMessage())) throw e;
                    failures.add("@" + name + " · " + e.getMessage());
                }
            }
        }

        var now = Instant.now();
        var timezone = ZoneId.of(zone);
        var period = ReportPeriod.select(year, start, timezone, now);
        if (users.isEmpty()) fail(String.join("\n", failures));
        try (var store = sync.open("gitlab|" + properties.baseUrl() + "|" + user.id())) {
            var batch = new GitLabBatch(client, period, timezone, now, parallelism, store);
            System.out.print(batch.collect(users, projects, new pt.workload.data.LocalDashboard(sync.directory())));
            System.out.println(store.summary());
        }
        assertTrue(failures.isEmpty(), () -> String.join("\n", failures));
    }
}
