package pt.workload.integration.jira;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

final class JiraTimeline {
    record State(String owner, String status, LocalDate deadline) {
        State before(JsonNode change) {
            String previous = change.path("from").asText(null);
            return switch (change.path("fieldId").asText(change.path("field").asText())) {
                case "assignee" -> new State(previous, status, deadline);
                case "status" -> new State(owner, change.path("fromString").asText("Desconhecido"), deadline);
                case "duedate" -> new State(owner, status, date(previous));
                default -> this;
            };
        }
    }

    private final NavigableMap<Instant, State> states = new TreeMap<>();

    JiraTimeline(JsonNode fields, List<JsonNode> history) {
        var current = new State(fields.at("/assignee/accountId").asText(null),
                fields.at("/status/name").asText("Desconhecido"), date(fields.path("duedate").asText(null)));
        // Jira devolve as alterações por ordem cronológica. Desfazer também as posteriores ao trimestre.
        for (var event : history.reversed()) {
            var previous = current;
            for (var item : event.path("items")) previous = previous.before(item);
            if (!previous.equals(current)) states.putIfAbsent(instant(event.get("created")), current);
            current = previous;
        }
        states.putIfAbsent(instant(fields.get("created")), current);
    }

    void visit(Instant start, Instant end, JiraMonth.Activity activity) {
        var entry = states.lowerEntry(start);
        State previous = entry == null ? null : entry.getValue();
        Instant cursor = start;
        activity.start(previous);
        for (var change : states.subMap(start, true, end, false).entrySet()) {
            activity.elapsed(previous, cursor, change.getKey());
            activity.transition(previous, change.getValue());
            cursor = change.getKey();
            previous = change.getValue();
        }
        activity.elapsed(previous, cursor, end);
    }

    private static Instant instant(JsonNode node) {
        return Instant.parse(node.asText().replaceFirst("([+-]\\d{2})(\\d{2})$", "$1:$2"));
    }

    private static LocalDate date(String value) {
        return value == null ? null : LocalDate.parse(value.substring(0, 10));
    }
}
