package pt.workload.integration.jira;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;

final class JiraCoverage {
    private int size;
    private final Map<String, Integer> counts = new HashMap<>();

    void add(JsonNode fields) {
        size++;
        fields.forEachEntry((id, value) -> {
            if (JiraSync.filled(value)) counts.merge(id, 1, Integer::sum);
        });
    }

    int size() {
        return size;
    }

    int count(String id) {
        return counts.getOrDefault(id, 0);
    }

    String ratio(String id) {
        return size == 0 ? "—" : "%d/%d (%.1f%%)".formatted(count(id), size, 100.0 * count(id) / size);
    }
}
