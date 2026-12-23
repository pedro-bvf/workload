package pt.workload.integration.gitlab;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class GitLabMonth {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private final Instant start;
    private final Instant end;
    private final ZoneId zone;
    final List<Map<String,Object>> requests = new ArrayList<>();

    String month() {
        return YearMonth.from(start.atZone(zone)).toString();
    }

    private final List<String> rows = new ArrayList<>();
    private final Set<String> issues = new TreeSet<>();
    private final Set<String> repositories = new TreeSet<>();
    private final Map<String, Integer> pipelines = new TreeMap<>();
    private int created, merged, closed, open, reviewed, approved;
    private Duration total = Duration.ZERO;

    GitLabMonth(Instant start, Instant end, ZoneId zone) {
        this.start = start;
        this.end = end;
        this.zone = zone;
    }

    boolean contains(Instant date) {
        return !date.isBefore(start) && date.isBefore(end);
    }

    void addOwn(JsonNode mr, NavigableMap<Instant, String> timeline) {
        var last = timeline.lowerEntry(end);
        if (last == null) return;
        var flags = new ArrayList<String>();
        var creation = Instant.parse(mr.path("created_at").asText());
        if (contains(creation)) {
            created++;
            flags.add("criado " + date(creation));
        }
        if (mr.hasNonNull("merged_at")) {
            var merge = Instant.parse(mr.get("merged_at").asText());
            if (contains(merge)) {
                merged++;
                var duration = Duration.between(creation, merge);
                total = total.plus(duration);
                flags.add("integrado " + date(merge) + " em " + duration(duration));
            }
        }
        if (timeline.subMap(start, true, end, false).containsValue("closed")) {
            closed++;
            flags.add("fechado");
        }
        if (Set.of("opened", "reopened", "open").contains(last.getValue())) {
            open++;
            flags.add("aberto no corte");
        }
        if (!flags.isEmpty()) {
            var item = addRow(mr, "Próprio · " + String.join(", ", flags));
            item.put("created", contains(creation));
            item.put("merged", mr.hasNonNull("merged_at") && contains(Instant.parse(mr.get("merged_at").asText())));
            item.put("closed", timeline.subMap(start, true, end, false).containsValue("closed"));
            item.put("open", Set.of("opened", "reopened", "open").contains(last.getValue()));
        }
    }

    void addReview(JsonNode mr, boolean hasApproval) {
        reviewed++;
        if (hasApproval) approved++;
        var item = addRow(mr, hasApproval ? "Revisto e aprovado" : "Revisto");
        item.put("reviewed", true);
        item.put("approved", hasApproval);
    }

    private Map<String,Object> addRow(JsonNode mr, String label) {
        String project = GitLabActivityReport.repository(mr);
        repositories.add(project);
        String pipeline = mr.at("/head_pipeline/status").asText(mr.at("/pipeline/status").asText("sem dados"));
        pipelines.merge(pipeline, 1, Integer::sum);
        var keys = GitLabSync.issueKeys(mr);
        issues.addAll(keys);
        rows.add(project + "!" + mr.path("iid").asInt() + " · " + label + " · " + pipeline
                + " · Jira " + (keys.isEmpty() ? "—" : String.join(", ", keys)));
        var item = new LinkedHashMap<String,Object>();
        item.put("id", "!" + mr.path("iid").asInt());
        item.put("application", project);
        item.put("keys", keys);
        item.put("pipeline", pipeline);
        item.put("activity", label);
        requests.add(item);
        return item;
    }

    private String date(Instant value) {
        return DATE.format(value.atZone(zone));
    }

    private static String duration(Duration value) {
        return value.toHours() + " h " + value.toMinutesPart() + " min";
    }

    String render() {
        var month = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("pt-PT"));
        return """

                %s · até %s (%s)
                Próprios · criados %d · integrados %d · fechados %d · abertos no corte %d
                Tempo médio até à integração · %s
                Colaboração · revistos %d · aprovados %d
                Repositórios %d · referências Jira distintas %d · última pipeline observada por MR %s
                %s
                """.formatted(month.format(start.atZone(zone)), date(end.minusNanos(1)), zone,
                created, merged, closed, open, merged == 0 ? "—" : duration(total.dividedBy(merged)),
                reviewed, approved, repositories.size(), issues.size(), pipelines, String.join("\n", rows));
    }
}
