package pt.workload.integration.gitlab;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.time.Instant;
import java.util.*;

// Uma unidade de recolha por (project_id, iid), independentemente do número de colaboradores.
final class GitLabRequest {
    private final GitLabSync sync;
    private final JsonNode mr;
    private final Instant start;
    private final Instant end;
    private GitLabActivityReport owner;
    private final Map<Long, GitLabActivityReport> reviewers = new HashMap<>();

    GitLabRequest(GitLabSync sync, JsonNode mr, Instant start, Instant end) {
        this.sync = sync;
        this.mr = mr;
        this.start = start;
        this.end = end;
    }

    void owner(GitLabActivityReport report) {
        owner = report;
    }

    void reviewer(GitLabActivityReport report) {
        reviewers.put(report.userId(), report);
    }

    Runnable load() throws InterruptedException, IOException {
        var updates = new ArrayList<Runnable>();
        var timeline = new TreeMap<Instant, String>();
        if (owner != null) {
            putDate(timeline, mr, "created_at", "opened");
            putDate(timeline, mr, "closed_at", "closed");
            putDate(timeline, mr, "merged_at", "merged");
            try {
                for (var event : sync.load(mr, "states")) {
                    putDate(timeline, event, "created_at", event.path("state").asText());
                }
            } catch (IOException e) {
                checkLimit(e);
                updates.add(() -> owner.warn("histórico indisponível, estados estimados pelas datas"));
            }
        }

        var comments = new HashMap<Long, Set<Instant>>();
        var approvals = new HashMap<Long, Set<Instant>>();
        if (!reviewers.isEmpty()) collectReviews(comments, approvals, updates);
        var participants = new HashSet<>(comments.keySet());
        participants.addAll(approvals.keySet());
        if (owner != null || !participants.isEmpty()) {
            var details = details(participants, updates);
            if (owner != null) updates.add(() -> owner.own(details, timeline));
            for (long id : participants) {
                updates.add(() -> reviewers.get(id).review(details, comments.getOrDefault(id, Set.of()),
                        approvals.getOrDefault(id, Set.of())));
            }
        }
        return () -> updates.forEach(Runnable::run);
    }

    private void collectReviews(Map<Long, Set<Instant>> comments, Map<Long, Set<Instant>> approvals,
                                List<Runnable> updates) throws InterruptedException, IOException {
        var datedApprovals = new HashSet<Long>();
        try {
            for (var note : sync.load(mr, "notes")) {
                long id = note.path("user").asLong();
                if (!reviewers.containsKey(id)) continue;
                if (!note.path("approved").asBoolean()) {
                    record(comments, id, note.get("created_at"));
                } else {
                    datedApprovals.add(id);
                    record(approvals, id, note.get("created_at"));
                }
            }
        } catch (IOException e) {
            checkLimit(e);
            updates.add(() -> reviewers.values().forEach(r -> r.warn("comentários indisponíveis")));
        }
        try {
            for (var approval : sync.load(mr, "approvals")) {
                long id = approval.path("user").asLong();
                if (!reviewers.containsKey(id)) continue;
                if (approval.hasNonNull("approved_at")) {
                    record(approvals, id, approval.get("approved_at"));
                } else if (!datedApprovals.contains(id)) {
                    updates.add(() -> reviewers.get(id).warn("aprovação sem data excluída"));
                }
            }
        } catch (IOException e) {
            checkLimit(e);
            updates.add(() -> reviewers.values().forEach(r -> r.warn("aprovações limitadas às notas de sistema")));
        }
    }

    private void record(Map<Long, Set<Instant>> dates, long id, JsonNode timestamp) {
        Instant date = Instant.parse(timestamp.asText());
        if (!date.isBefore(start) && date.isBefore(end)) dates.computeIfAbsent(id, k -> new HashSet<>()).add(date);
    }

    private JsonNode details(Set<Long> participants, List<Runnable> updates) throws InterruptedException, IOException {
        try {
            return sync.load(mr, "details");
        } catch (IOException e) {
            checkLimit(e);
            updates.add(() -> {
                if (owner != null) owner.warn("detalhes indisponíveis");
                participants.forEach(id -> reviewers.get(id).warn("detalhes indisponíveis"));
            });
            return mr;
        }
    }

    private static void checkLimit(IOException e) throws IOException {
        if ("HTTP 429".equals(e.getMessage())) throw e;
    }

    private static void putDate(Map<Instant, String> timeline, JsonNode node, String field, String state) {
        if (node.hasNonNull(field)) timeline.put(Instant.parse(node.get(field).asText()), state);
    }
}
