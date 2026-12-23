package pt.workload.integration.jira;

import com.fasterxml.jackson.databind.JsonNode;

import pt.workload.integration.sync.SyncStore;
import java.io.IOException;
import java.time.Instant;
import java.util.*;

final class JiraActivityReport {
    final Map<String, Object> dashboard = new LinkedHashMap<>();
    private final JiraSync sync;
    private final JiraReportSettings settings;

    JiraActivityReport(JiraClient client, JiraReportSettings settings) {
        this(client, settings, null);
    }

    JiraActivityReport(JiraClient client, JiraReportSettings settings, SyncStore store) {
        this.sync = new JiraSync(client, store, settings.sprint(), settings.effort());
        this.settings = settings;
    }

    String collect(String account, Instant now) throws IOException, InterruptedException {
        var months = new LinkedHashMap<String, JiraMonth>();
        var period = settings.period();
        var cutoff = period.cutoff(settings.zone(), now);
        for (var month = period.first(); month.atDay(1).atStartOfDay(settings.zone()).toInstant().isBefore(cutoff);
             month = month.plusMonths(1)) {
            months.put(month.toString(), new JiraMonth(month, cutoff, account, settings));
        }

        var coverage = new JiraCoverage();
        var names = new HashMap<String, String>();
        var ids = new TreeSet<>(List.of("duedate", "resolutiondate", "timeoriginalestimate", "timespent",
                "issuetype", "priority", "labels", settings.sprint(), settings.effort()));
        for (var issue : sync.collect(query(account))) {
            issue.path("names").forEachEntry((key, name) -> names.put(key, name.asText()));
            var fields = issue.get("fields");
            var history = new ArrayList<JsonNode>();
            issue.get("history").forEach(history::add);
            var timeline = new JiraTimeline(fields, history);
            boolean included = false;
            for (var month : months.values()) {
                if (month.add(timeline, fields, issue.path("key").asText())) included = true;
            }
            if (included) {
                coverage.add(fields);
                fields.fieldNames().forEachRemaining(ids::add);
            }
        }

        months.forEach((key, month) -> dashboard.put(key, month.tasks));
        var out = new StringBuilder("\nJira · ").append(settings.zone()).append(" · consulta ").append(now)
                .append("\nTipos, prioridades, etiquetas, sprints, esforço e horas à data da consulta\n");
        months.forEach((key, month) -> out.append(key).append(month.render()));
        out.append("\nPreenchimento atual por tarefa distinta · ausente ou vazio conta como não preenchido\n");
        out.append("Campo | ").append(String.join(" | ", months.keySet())).append(" | Período (tarefas distintas ")
                .append(coverage.size()).append(")\n");
        for (String id : ids) {
            out.append(names.getOrDefault(id, id)).append(" [").append(id).append("]");
            for (var month : months.values()) out.append(" | ").append(month.coverage.ratio(id));
            out.append(" | ").append(coverage.ratio(id)).append('\n');
        }
        return out.toString();
    }

    private String query(String account) {
        // Margem para o fuso do perfil Jira. Os limites exatos são aplicados ao histórico.
        var first = settings.period().first().atDay(1).minusDays(1);
        var after = settings.period().until().atDay(1).plusDays(1);
        String user = account.replace("\\", "\\\\").replace("\"", "\\\"");
        return "assignee WAS \"" + user + "\" AND created < \"" + after
                + "\" AND (updated >= \"" + first + "\" OR (assignee = \"" + user + "\" AND statusCategory != Done)) ORDER BY key";
    }
}
