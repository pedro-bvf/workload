package pt.workload.integration.gitlab;

import pt.workload.integration.ReportPeriod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pt.workload.integration.sync.SyncStore;
import java.nio.file.Path;
import java.time.Duration;
import pt.workload.config.GitLabProperties;
import pt.workload.config.Secret;
import pt.workload.integration.gitlab.model.GitLabUser;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static pt.workload.integration.StubHttpClient.responses;

class GitLabActivityReportTest {
    private static final String BASE = "https://gitlab.example.org/api/v4/";
    private static final String PAGE = "per_page=100&page=1";
    private static final String PERIOD = "created_before=2026-12-23T12:00:00Z&updated_after=2026-09-30T23:00:00Z";
    private static final String OWN = """
            {"project_id":5,"iid":396,"author":{"id":12},"references":{"full":"team/app!396"},
             "created_at":"2026-10-26T17:22:50.746+01:00","merged_at":"2026-11-10T10:58:34.977+01:00",
             "source_branch":"feat/STO1-2213_retry","title":"private STO1-2213","head_pipeline":{"status":"success"}}""";
    private static final String OTHER = """
            {"project_id":5,"iid":7,"author":{"id":42},"references":{"full":"team/app!7"}}""";

    @Test
    void carriesOpenRequestsAndReplaysCloseAndReopenInDateOrder() throws Exception {
        String carried = """
                {"project_id":5,"iid":1,"author":{"id":12},"references":{"full":"team/app!1"},
                 "created_at":"2026-09-10T00:00:00Z","state":"opened"}""";
        var data = new HashMap<String, String>();
        String own = BASE + "merge_requests?scope=all&author_id=12&";
        data.put(own + PERIOD + "&" + PAGE, "[" + carried + "]");
        data.put(own + "created_before=2026-12-23T12:00:00Z&state=opened&" + PAGE, "[" + carried + "]");
        data.put(BASE + "projects/team%2Fapp/merge_requests?scope=all&" + PERIOD + "&" + PAGE, "[]");
        String request = BASE + "projects/5/merge_requests/1";
        data.put(request, carried);
        data.put(request + "/resource_state_events?" + PAGE, """
                [{"state":"reopened","created_at":"2026-12-01T00:00:00Z"},
                 {"state":"closed","created_at":"2026-11-01T00:00:00Z"}]""");
        String[] parts = collect(data).split("(?:outubro|novembro|dezembro) 2026");
        assertTrue(parts[1].contains("criados 0 · integrados 0 · fechados 0 · abertos no corte 1"));
        assertTrue(parts[2].contains("fechados 1 · abertos no corte 0"));
        assertTrue(parts[3].contains("fechados 0 · abertos no corte 1"));
    }

    private String collect(HashMap<String, String> data) throws Exception {
        var client = new GitLabClient(responses(data), new GitLabProperties(BASE, new Secret("test"), "team/app", 396));
        var report = new GitLabBatch(client, ReportPeriod.quarter(java.time.YearMonth.of(2026, 10)), ZoneId.of("Europe/Lisbon"),
                Instant.parse("2026-12-23T12:00:00Z"), 2);
        return report.collect(List.of(new GitLabUser(12, "demo")), "team/app");
    }

    @Test
    void separatesCreationMergeAndReviewsAcrossPagesAndMonths() throws Exception {
        var data = new HashMap<String, String>();
        String own = BASE + "merge_requests?scope=all&author_id=12&";
        data.put(own + PERIOD + "&" + PAGE, "[" + OWN + "]");
        data.put(own + "created_before=2026-12-23T12:00:00Z&state=opened&" + PAGE, "[]");
        String project = BASE + "projects/team%2Fapp/merge_requests?scope=all&" + PERIOD + "&per_page=100&page=";
        data.put(project + "1", "[" + String.join(",", Collections.nCopies(100, OWN)) + "]");
        data.put(project + "2", "[" + OTHER + "," + OTHER + "]");
        String requests = BASE + "projects/5/merge_requests/";
        data.put(requests + "396/resource_state_events?" + PAGE, "[]");
        data.put(requests + "396", OWN);
        data.put(requests + "7", OTHER);
        data.put(requests + "7/notes?" + PAGE, """
                [{"author":{"id":42},"created_at":"2026-10-05T00:00:00Z"},
                 {"author":{"id":12},"created_at":"2026-11-05T00:00:00Z"},
                 {"author":{"id":12},"created_at":"2026-11-06T00:00:00Z"},
                 {"author":{"id":12},"system":true,"body":"approved this merge request","created_at":"2026-12-01T00:00:00Z"}]""");
        data.put(requests + "7/approvals", """
                {"approved_by":[{"user":{"id":12},"approved_at":"2026-12-01T00:00:00Z"}]}""");
        String output = collect(data);
        assertFalse(output.contains("private"));
        String[] parts = output.split("(?:outubro|novembro|dezembro) 2026");
        assertTrue(parts[1].contains("criados 1 · integrados 0 · fechados 0 · abertos no corte 1"));
        assertTrue(parts[1].contains("revistos 0 · aprovados 0"));
        assertTrue(parts[1].contains("success · Jira STO1-2213"));
        assertTrue(parts[2].contains("criados 0 · integrados 1 · fechados 0 · abertos no corte 0"));
        assertTrue(parts[2].contains("353 h 35 min"));
        assertTrue(parts[2].contains("revistos 1 · aprovados 0"));
        assertTrue(parts[3].contains("revistos 1 · aprovados 1"));
        assertFalse(parts[3].contains("!396"));
    }

    @Test
    void sharesProjectAndRequestDataWithoutMixingAuthorsOrReviews() throws Exception {
        var data = new HashMap<String, String>();
        var author = new GitLabUser(12, "author");
        var reviewer = new GitLabUser(34, "reviewer");
        for (var user : List.of(author, reviewer)) {
            String own = BASE + "merge_requests?scope=all&author_id=" + user.id() + "&";
            data.put(own + PERIOD + "&" + PAGE, user == author ? "[" + OWN + "]" : "[]");
            data.put(own + "created_before=2026-12-23T12:00:00Z&state=opened&" + PAGE, "[]");
        }
        String project = BASE + "projects/team%2Fapp/merge_requests?scope=all&" + PERIOD + "&" + PAGE;
        data.put(project, "[" + OWN + "," + OTHER + "," + OTHER + "]");
        String requests = BASE + "projects/5/merge_requests/";
        data.put(requests + "396/resource_state_events?" + PAGE, "[]");
        data.put(requests + "396", OWN);
        data.put(requests + "396/notes?" + PAGE, """
                [{"author":{"id":12},"created_at":"2026-10-28T00:00:00Z"},
                 {"author":{"id":34},"created_at":"2026-10-29T00:00:00Z"}]""");
        data.put(requests + "396/approvals", """
                {"approved_by":[{"user":{"id":34},"approved_at":"2026-11-02T00:00:00Z"}]}""");
        data.put(requests + "7", OTHER);
        data.put(requests + "7/notes?" + PAGE, """
                [{"author":{"id":12},"created_at":"2026-12-05T00:00:00Z"},
                 {"author":{"id":34},"created_at":"2026-12-06T00:00:00Z"}]""");
        data.put(requests + "7/approvals", """
                {"approved_by":[{"user":{"id":12},"approved_at":"2026-12-07T00:00:00Z"}]}""");

        var calls = Collections.synchronizedList(new ArrayList<String>());
        var client = new GitLabClient(responses(data, calls::add),
                new GitLabProperties(BASE, new Secret("test"), "team/app", 396));
        var batch = new GitLabBatch(client, ReportPeriod.quarter(java.time.YearMonth.of(2026, 10)), ZoneId.of("Europe/Lisbon"),
                Instant.parse("2026-12-23T12:00:00Z"), 3);
        String first = batch.collect(List.of(author), "team/app");
        String second = batch.collect(List.of(reviewer), "team/app");
        assertEquals(17, calls.size());
        assertFalse(first.contains("!396 · Revisto"));
        assertTrue(first.contains("!7 · Revisto e aprovado"));
        assertTrue(second.contains("!396 · Revisto ·"));
        assertTrue(second.contains("!396 · Revisto e aprovado"));
        assertTrue(second.contains("!7 · Revisto ·"));
        calls.clear();
        assertEquals(first + second, batch.collect(List.of(author, reviewer, author), "team/app"));
        assertEquals(12, calls.size());
        assertEquals(data.keySet(), Set.copyOf(calls));
    }

    @Test
    void refreshesOnlyChangedRequestsAcrossRestarts(@TempDir Path path) throws Exception {
        var data = new HashMap<String, String>();
        String own = BASE + "merge_requests?scope=all&author_id=12&";
        String project = BASE + "projects/team%2Fapp/merge_requests?scope=all&" + PERIOD + "&" + PAGE;
        String first = OWN.replace("{\"project_id\"", "{\"updated_at\":\"v1\",\"project_id\"");
        String second = OTHER.replace("{\"project_id\"", "{\"updated_at\":\"v1\",\"project_id\"");
        data.put(own + PERIOD + "&" + PAGE, "[" + first + "]");
        data.put(own + "created_before=2026-12-23T12:00:00Z&state=opened&" + PAGE, "[]");
        data.put(project, "[" + first + "," + second + "]");
        String requests = BASE + "projects/5/merge_requests/";
        data.put(requests + "396/resource_state_events?" + PAGE, "[]");
        data.put(requests + "396", OWN);
        data.put(requests + "7", OTHER);
        data.put(requests + "7/notes?" + PAGE, """
                [{"author":{"id":12},"created_at":"2026-11-05T00:00:00Z","body":"private"}]""");
        data.put(requests + "7/approvals", "{\"approved_by\":[]}");
        var calls = Collections.synchronizedList(new ArrayList<String>());
        var client = new GitLabClient(responses(data, calls::add),
                new GitLabProperties(BASE, new Secret("test"), "team/app", 396));
        String initial = sync(path, client);
        assertEquals(8, calls.size());
        calls.clear();
        assertEquals(initial, sync(path, client));
        assertEquals(3, calls.size());
        calls.clear();
        data.put(project, "[" + first + "," + second.replace("v1", "v2") + "]");
        data.put(requests + "7/approvals", """
                {"approved_by":[{"user":{"id":12},"approved_at":"2026-11-05T02:00:00Z"}]}""");
        assertTrue(sync(path, client).contains("!7 · Revisto e aprovado"));
        assertEquals(6, calls.size());
        assertFalse(calls.contains(requests + "396"));
        data.put(project, "[]");
        assertFalse(sync(path, client).contains("!7 ·"));
    }

    private String sync(Path path, GitLabClient client) throws Exception {
        try (var db = new SyncStore(path, "gitlab", Duration.ofDays(7), false)) {
            var batch = new GitLabBatch(client, ReportPeriod.quarter(java.time.YearMonth.of(2026, 10)), ZoneId.of("Europe/Lisbon"),
                    Instant.parse("2026-12-23T12:00:00Z"), 3, db);
            return batch.collect(List.of(new GitLabUser(12, "demo")), "team/app");
        }
    }

    @Test
    void publishesOnlyMonthsWithinTheSelectedYear(@TempDir Path path) throws Exception {
        var now = Instant.parse("2027-03-15T12:00:00Z");
        var zone = ZoneId.of("Europe/Lisbon");
        var data = new HashMap<String, String>();
        String own = BASE + "merge_requests?scope=all&author_id=12&created_before=2027-01-01T00:00:00Z&";
        String updated = "updated_after=2026-01-01T00:00:00Z&" + PAGE;
        data.put(own + updated, "[" + OWN + "]");
        data.put(own + "state=opened&" + PAGE, "[]");
        data.put(BASE + "projects/team%2Fapp/merge_requests?scope=all&created_before=2027-01-01T00:00:00Z&" + updated, "[]");
        data.put(BASE + "projects/5/merge_requests/396/resource_state_events?" + PAGE, "[]");
        data.put(BASE + "projects/5/merge_requests/396", OWN);
        var client = new GitLabClient(responses(data), new GitLabProperties(BASE, new Secret("test"), "team/app", 396));
        var batch = new GitLabBatch(client, ReportPeriod.select("2026", "", zone, now), zone, now, 2);
        var dashboard = new pt.workload.data.LocalDashboard(path);
        batch.collect(List.of(new GitLabUser(12, "demo")), "team/app", dashboard);
        var months = dashboard.read("demo");
        assertEquals(12, months.size());
        assertTrue(months.at("/2026-01/gitlab/items").isEmpty());
        assertTrue(months.at("/2026-10/gitlab/items/0/created").asBoolean());
        assertTrue(months.at("/2026-11/gitlab/items/0/merged").asBoolean());
        assertTrue(months.has("2026-12"));
    }
}
