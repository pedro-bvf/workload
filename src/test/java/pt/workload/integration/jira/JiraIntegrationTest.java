package pt.workload.integration.jira;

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
import pt.workload.config.JiraProperties;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.ArrayList;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("poc")
@EnableConfigurationProperties(SyncProperties.class)
@EnabledIfSystemProperty(named = "workload.poc", matches = "jira")
class JiraIntegrationTest {
    @Value("${jira.report.start}")
    private String start;

    @Value("${workload.year}")
    private String year;
    @Value("${jira.report.zone}")
    private String zone;
    @Value("${jira.report.sprint}")
    private String sprint;
    @Value("${jira.report.effort}")
    private String effort;
    @Value("${jira.report.done}")
    private Set<String> done;
    @Value("${jira.report.waiting}")
    private Set<String> waiting;

    @Value("${workload.user}")
    private String username;

    @Value("${workload.users}")
    private String usernames;

    @Value("${jira.report.email-domain}")
    private List<String> emailDomains;

    @Autowired
    private SyncProperties sync;

    @Test
    void reportsActivity(@Autowired JiraClient client, @Autowired JiraService jira, @Autowired JiraProperties properties)
            throws Exception {
        assertFalse(properties.email().isBlank(), "Falta JIRA_EMAIL");
        assertFalse(properties.token().value().isBlank(), "Falta JIRA_TOKEN");
        assertFalse(properties.cloudId().isBlank(), "Falta JIRA_CLOUD_ID");

        String viewer = jira.currentAccountId();
        assertFalse(viewer.isBlank());
        var names = Collaborators.select(username, usernames);
        boolean self = names.isEmpty();
        if (self) {
            names.add(properties.email().split("@")[0]);
            var issue = jira.issue(properties.issueKey(), viewer);
            assertEquals(properties.issueKey(), issue.key());

            System.out.printf("%s · %s · responsável é a conta ligada: %s%n",
                    issue.key(), issue.status(), issue.assignedToAccount() ? "sim" : "não");
        }

        var now = Instant.now();
        var timezone = ZoneId.of(zone);
        var period = ReportPeriod.select(year, start, timezone, now);
        var settings = new JiraReportSettings(period, timezone, sprint, effort, done, waiting);
        String source = String.join("|", "jira", properties.baseUrl(), properties.cloudId(), viewer, sprint, effort);
        var dashboard = new pt.workload.data.LocalDashboard(sync.directory());
        var failures = new ArrayList<String>();
        try (var store = sync.open(source)) {
            for (String name : names) {
                System.out.println("Jira · colaborador @" + name);
                try {
                    String account = self ? viewer : jira.accountIdByUsername(name, emailDomains);
                    var report = new JiraActivityReport(client, settings, store);
                    System.out.print(report.collect(account, now));
                    dashboard.publish(name, "jira", now, report.dashboard, false);
                } catch (IOException e) {
                    if ("HTTP 429".equals(e.getMessage())) throw e;
                    failures.add("@" + name + " · " + e.getMessage());
                }
            }
            System.out.println(store.summary());
        }
        assertTrue(failures.isEmpty(), () -> String.join("\n", failures));
    }
}
