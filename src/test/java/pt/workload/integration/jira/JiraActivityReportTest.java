package pt.workload.integration.jira;

import pt.workload.integration.ReportPeriod;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pt.workload.integration.sync.SyncStore;
import java.nio.file.Path;
import pt.workload.config.JiraProperties;
import pt.workload.config.Secret;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static pt.workload.integration.StubHttpClient.responses;

class JiraActivityReportTest {
    private static final String BASE = "https://jira.example.org/demo/rest/api/3/";
    private static final String SEARCH = BASE + "search/jql?maxResults=50&expand=names"
            + "&fields=*all,-comment,-description,-attachment,-worklog&jql=" + URLEncoder.encode(
            "assignee WAS \"abc\" AND created < \"2027-01-02\" AND (updated >= \"2026-09-30\""
            + " OR (assignee = \"abc\" AND statusCategory != Done)) ORDER BY key", StandardCharsets.UTF_8);
    private final JiraReportSettings settings = new JiraReportSettings(ReportPeriod.quarter(java.time.YearMonth.of(2026, 10)),
            ZoneId.of("Europe/Lisbon"), "customfield_1", "customfield_2",
            Set.of("Resuelta", "Cerrada"), Set.of("En espera"));
    private final Instant now = Instant.parse("2026-12-23T12:00:00Z");
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void pagesSearchAndHistoryAndCountsDistinctIssues() throws Exception {
        var data = new HashMap<String, String>();
        String task = """
                {"key":"TEST-1","fields":{"created":"2026-09-30T23:00:00Z","assignee":{"accountId":"abc"},
                 "status":{"name":"Cerrada"},"duedate":"2026-10-10","labels":["back","api"],
                 "customfield_1":[{"name":"Sprint 1"}],"customfield_2":{"value":"M"},"timespent":3600}}""";
        data.put(SEARCH, """
                {"names":{"customfield_2":"Esfuerzo"},"issues":[%s],"nextPageToken":"a+b"}""".formatted(task));
        data.put(SEARCH + "&nextPageToken=a%2Bb", """
                {"issues":[%s,{"key":"TEST-2","fields":{"created":"2026-09-01T10:00:00Z",
                 "assignee":{"accountId":"other"},"status":{"name":"En progreso"},"customfield_2":null}}]}""".formatted(task));
        data.put(BASE + "issue/TEST-1/changelog?startAt=0&maxResults=100", """
                {"total":2,"values":[{"created":"2026-11-01T00:00:00.000+0000",
                "items":[{"fieldId":"status","fromString":"En espera"}]}]}""");
        data.put(BASE + "issue/TEST-1/changelog?startAt=1&maxResults=100", """
                {"total":2,"values":[{"created":"2026-12-01T00:00:00Z",
                "items":[{"fieldId":"status","fromString":"Resuelta"}]}]}""");
        data.put(BASE + "issue/TEST-2/changelog?startAt=0&maxResults=100", """
                {"isLast":true,"values":[{"created":"2026-10-03T00:00:00Z",
                "items":[{"fieldId":"assignee","from":"abc"}]}]}""");
        String output = collect(data);
        assertTrue(output.contains("Transitadas 1 · recebidas 1 · reabertas 0 · transferidas em aberto 1"));
        assertTrue(output.contains("Concluídas 0 · em aberto 1 · bloqueadas 1 · fora do prazo 1"));
        assertTrue(output.contains("En espera=44700"));
        assertTrue(output.contains("Sprints {Sprint 1=1"));
        assertTrue(output.contains("2026-11-30 · tarefas distintas 1"));
        assertTrue(output.contains("Concluídas 1 · em aberto 0"));
        assertTrue(output.contains("2026-12-23 · tarefas distintas 0"));
        assertTrue(output.replace(',', '.').contains("Esfuerzo [customfield_2] | 1/2 (50.0%) | 1/1 (100.0%) | — | 1/2 (50.0%)"));
    }

    @Test
    void reopensAndUndoesFutureDeadlineChanges() throws Exception {
        var fields = mapper.readTree("""
                {"created":"2026-08-01T00:00:00Z","assignee":{"accountId":"abc"},
                 "status":{"name":"En progreso"},"duedate":"2027-01-01"}""");
        var timeline = new JiraTimeline(fields, List.of(
                mapper.readTree("""
                        {"created":"2026-12-03T10:00:00Z","items":[{"field":"status","fromString":"Cerrada"}]}"""),
                mapper.readTree("""
                        {"created":"2026-12-24T10:00:00Z","items":[{"field":"duedate","from":"2026-12-22"}]}""")));
        var month = new JiraMonth(YearMonth.of(2026, 12), now, "abc", settings);
        assertTrue(month.add(timeline, fields));
        assertTrue(month.render().contains("reabertas 1"));
        assertTrue(month.render().contains("fora do prazo 1"));
    }

    @Test
    void distinguishesEmptyValuesFromZeroAndFalse() throws Exception {
        var coverage = new JiraCoverage();
        assertEquals("—", coverage.ratio("empty"));
        coverage.add(mapper.readTree("""
                {"empty":"  ","none":null,"list":[],"object":{},"nested":[null,""],"zero":0,"flag":false}"""));
        for (String id : List.of("empty","none","list","object","nested","absent")) assertEquals(0, coverage.count(id));
        assertEquals(1, coverage.count("zero"));
        assertEquals(1, coverage.count("flag"));
    }

    private String collect(Map<String, String> data) throws Exception {
        var properties = new JiraProperties("https://jira.example.org/{cloudId}/rest/api/3/", "demo",
                "demo@example.org", new Secret("test"), "TEST-1");
        return new JiraActivityReport(new JiraClient(responses(data), properties), settings).collect("abc", now);
    }

    @Test
    void syncsOnlyNewOrChangedIssuesAndIgnoresRemovedOnes(@TempDir Path path) throws Exception {
        var data = new HashMap<String, String>();
        String index = SEARCH.replace("*all,-comment,-description,-attachment,-worklog", "updated");
        String query = SEARCH.substring(0, SEARCH.indexOf("&jql=")) + "&jql="
                + URLEncoder.encode("key in (TEST-1) ORDER BY key", StandardCharsets.UTF_8);
        data.put(index, """
                {"issues":[{"key":"TEST-1","fields":{"updated":"r1"}}]}""");
        data.put(query, """
                {"issues":[{"key":"TEST-1","fields":{"created":"2026-10-10T00:00:00Z",
                 "status":{"name":"En espera"},"assignee":{"accountId":"abc"},"updated":"r1",
                 "summary":"private","labels":["back"]}}]}""");
        data.put(BASE + "issue/TEST-1/changelog?startAt=0&maxResults=100", "{\"values\":[],\"total\":0}");
        var calls = new ArrayList<String>();
        var client = new JiraClient(responses(data, calls::add), new JiraProperties(
                "https://jira.example.org/{cloudId}/rest/api/3/", "demo", "demo@example.org", new Secret("test"), "TEST-1"));
        String initial = sync(path, client);
        assertTrue(initial.contains("bloqueadas 1"));
        assertEquals(3, calls.size());
        calls.clear();
        assertEquals(initial, sync(path, client));
        assertEquals(List.of(index), calls);
        data.put(index, data.get(index).replace("r1", "r2"));
        data.put(query, data.get(query).replace("r1", "r2").replace("En espera", "Cerrada"));
        assertTrue(sync(path, client).contains("Concluídas 1"));
        data.put(index, "{\"issues\":[]}");
        assertFalse(sync(path, client).contains("Concluídas 1"));
    }

    private String sync(Path path, JiraClient client) throws Exception {
        try (var db = new SyncStore(path, "jira", Duration.ofDays(7), false)) {
            return new JiraActivityReport(client, settings, db).collect("abc", now);
        }
    }

    @Test
    void sharesIssueHistoryAcrossUsersAndSeparatesMonthlyAssignments(@TempDir Path path) throws Exception {
        var data = new HashMap<String, String>();
        String index = SEARCH.replace("*all,-comment,-description,-attachment,-worklog", "updated")
                .replace("2026-09-30", "2025-12-31");
        data.put(index, """
                {"issues":[{"key":"TEST-1","fields":{"updated":"r1"}}]}""");
        data.put(index.replace("abc", "xyz"), data.get(index));
        data.put(SEARCH.substring(0, SEARCH.indexOf("&jql=")) + "&jql="
                + URLEncoder.encode("key in (TEST-1) ORDER BY key", StandardCharsets.UTF_8), """
                {"issues":[{"key":"TEST-1","fields":{"created":"2025-12-21T00:00:00Z",
                 "status":{"name":"En espera"},"assignee":{"accountId":"xyz"},"updated":"r1"}}]}""");
        data.put(BASE + "issue/TEST-1/changelog?startAt=0&maxResults=100", """
                {"values":[{"created":"2026-06-08T10:00:00Z",
                 "items":[{"fieldId":"assignee","from":"abc"}]}],"total":1}""");
        var calls = new ArrayList<String>();
        var client = new JiraClient(responses(data, calls::add), new JiraProperties(
                "https://jira.example.org/{cloudId}/rest/api/3/", "demo", "demo@example.org", new Secret("test"), "TEST-1"));
        var annual = new JiraReportSettings(ReportPeriod.select("2026", "", settings.zone(), now),
                settings.zone(), settings.sprint(), settings.effort(), settings.done(), settings.waiting());
        try (var db = new SyncStore(path, "jira", Duration.ofDays(7), false)) {
            var first = new JiraActivityReport(client, annual, db);
            var second = new JiraActivityReport(client, annual, db);
            first.collect("abc", now);
            second.collect("xyz", now);
            assertEquals(4, calls.size());
            assertEquals(12, first.dashboard.size());
            assertEquals(12, second.dashboard.size());
            assertEquals(1, ((List<?>) first.dashboard.get("2026-01")).size());
            assertEquals(List.of(), second.dashboard.get("2026-01"));
            assertEquals(List.of(), first.dashboard.get("2026-12"));
            assertEquals(1, ((List<?>) second.dashboard.get("2026-12")).size());
        }
    }
}
