package pt.workload.integration.jira;

import com.fasterxml.jackson.databind.JsonNode;
import pt.workload.integration.jira.JiraTimeline.State;

import java.time.*;
import java.util.*;

final class JiraMonth {
    private final Instant start;
    private final Instant end;
    private final LocalDate cutoff;
    private final String account;
    private final JiraReportSettings settings;
    private final Map<String, Integer> statuses = new TreeMap<>();
    private final Map<String, Integer> types = new TreeMap<>();
    private final Map<String, Integer> priorities = new TreeMap<>();
    private final Map<String, Integer> labels = new TreeMap<>();
    private final Map<String, Integer> sprints = new TreeMap<>();
    private final Map<String, Integer> effort = new TreeMap<>();
    private final Map<String, Duration> durations = new TreeMap<>();
    final List<Map<String,Object>> tasks = new ArrayList<>();
    final JiraCoverage coverage = new JiraCoverage();
    private int carried, received, reopened, transferred, completed, open, blocked, overdue;
    private long estimatedSeconds, spentSeconds;

    JiraMonth(YearMonth month, Instant now, String account, JiraReportSettings settings) {
        this.settings = settings;
        this.account = account;
        start = month.atDay(1).atStartOfDay(settings.zone()).toInstant();
        Instant next = month.plusMonths(1).atDay(1).atStartOfDay(settings.zone()).toInstant();
        end = next.isAfter(now) ? now : next;
        cutoff = end.minusNanos(1).atZone(settings.zone()).toLocalDate();
    }

    boolean add(JiraTimeline timeline, JsonNode fields) {
        return add(timeline, fields, "");
    }

    boolean add(JiraTimeline timeline, JsonNode fields, String key) {
        var activity = new Activity();
        timeline.visit(start, end, activity);
        if (activity.last == null) return false;

        if (activity.carriedIn) carried++;
        else if (activity.reactivated) reopened++;
        else received++;
        var last = activity.last;
        if (done(last)) completed++;
        else if (activity.left) transferred++;
        else {
            open++;
            if (settings.waiting().contains(last.status())) blocked++;
            if (last.deadline() != null && last.deadline().isBefore(cutoff)) overdue++;
        }
        var item = new LinkedHashMap<String,Object>();
        item.put("id", key);
        item.put("origin", activity.carriedIn ? "Transitadas" : activity.reactivated ? "Reabertas" : "Recebidas");
        item.put("result", done(last) ? "Concluídas" : activity.left ? "Transferidas" : "Em aberto");
        item.put("state", last.status());
        item.put("blocked", settings.waiting().contains(last.status()) && !activity.left && !done(last));
        item.put("due", last.deadline() == null ? null : last.deadline().toString());
        item.put("overdue", !activity.left && !done(last) && last.deadline() != null && last.deadline().isBefore(cutoff));
        item.put("category", fields.at("/issuetype/name").asText("—"));
        item.put("priority", fields.at("/priority/name").asText("—"));
        item.put("labels", fields.path("labels"));
        var sprintNames = new TreeSet<String>();
        fields.path(settings.sprint()).forEach(s -> sprintNames.add(value(s)));
        item.put("sprint", sprintNames);
        tasks.add(item);
        count(statuses, last.status());
        count(types, fields.at("/issuetype/name").asText("—"));
        count(priorities, fields.at("/priority/name").asText("—"));
        group(labels, fields.path("labels"));
        group(sprints, fields.path(settings.sprint()));
        group(effort, fields.path(settings.effort()));
        estimatedSeconds += fields.path("timeoriginalestimate").asLong();
        spentSeconds += fields.path("timespent").asLong();
        coverage.add(fields);
        return true;
    }

    private boolean mine(State state) {
        return state != null && account.equals(state.owner());
    }

    private boolean done(State state) {
        return settings.done().contains(state.status());
    }

    // Uma tarefa conta uma vez, mesmo com várias atribuições ou passagens de resolvida a fechada.
    final class Activity {
        private State last;
        private boolean carriedIn, reactivated, left;

        void start(State state) {
            carriedIn = mine(state) && !done(state);
            if (carriedIn) last = state;
        }

        void transition(State before, State after) {
            if (!mine(after)) {
                if (mine(before)) left = true;
                return;
            }
            if (last == null && done(after) && before != null && done(before)) return;
            if (last == null) reactivated = mine(before) && done(before);
            last = after;
            left = false;
        }

        void elapsed(State state, Instant from, Instant to) {
            if (mine(state) && !done(state) && to.isAfter(from)) {
                durations.merge(state.status(), Duration.between(from, to), Duration::plus);
            }
        }
    }

    private static void group(Map<String, Integer> totals, JsonNode field) {
        var values = new TreeSet<String>();
        if (field.isArray()) field.forEach(item -> values.add(value(item)));
        else values.add(value(field));
        values.removeIf(String::isBlank);
        if (values.isEmpty()) values.add("—");
        values.forEach(item -> count(totals, item));
    }

    private static String value(JsonNode item) {
        return item.path("name").asText(item.path("value").asText(item.asText("")));
    }

    private static void count(Map<String, Integer> totals, String value) {
        totals.merge(value, 1, Integer::sum);
    }

    String render() {
        var minutes = new TreeMap<String, Long>();
        durations.forEach((state, duration) -> minutes.put(state, duration.toMinutes()));
        return """

                Até %s · tarefas distintas %d
                Transitadas %d · recebidas %d · reabertas %d · transferidas em aberto %d
                Concluídas %d · em aberto %d · bloqueadas %d · fora do prazo %d
                Estados na última atribuição do mês %s
                Minutos por estado em aberto %s
                Tipos %s
                Prioridades %s
                Etiquetas %s
                Sprints %s
                Esforço de desenvolvimento %s
                Totais registados nas tarefas · estimativa %s · tempo gasto %s
                """.formatted(cutoff, coverage.size(), carried, received, reopened, transferred,
                completed, open, blocked, overdue, statuses, minutes, types, priorities, labels, sprints, effort,
                time("timeoriginalestimate", estimatedSeconds), time("timespent", spentSeconds));
    }

    private String time(String field, long seconds) {
        return coverage.count(field) == 0 ? "—" : "%.2f h".formatted(seconds / 3600.0);
    }
}
