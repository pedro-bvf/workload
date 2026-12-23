package pt.workload.integration.gitlab;

import com.fasterxml.jackson.databind.JsonNode;
import pt.workload.integration.gitlab.model.GitLabUser;

import java.time.*;
import java.util.*;

final class GitLabActivityReport {
    private final GitLabUser user;
    private final Set<String> projects = new TreeSet<>();
    private final List<GitLabMonth> months = new ArrayList<>();
    private final Map<String, Integer> warnings = new TreeMap<>();

    GitLabActivityReport(GitLabUser user, String configuredProjects, YearMonth first, ZoneId zone, Instant now) {
        this.user = user;
        for (String project : configuredProjects.split(",")) {
            if (!project.isBlank()) projects.add(project.strip());
        }
        Instant cursor = first.atDay(1).atStartOfDay(zone).toInstant();
        for (int i = 0; cursor.isBefore(now); i++) {
            var next = first.plusMonths(i + 1).atDay(1).atStartOfDay(zone).toInstant();
            var cutoff = next.isAfter(now) ? now : next;
            months.add(new GitLabMonth(cursor, cutoff, zone));
            cursor = cutoff;
        }
    }

    long userId() {
        return user.id();
    }

    Set<String> projects() {
        return projects;
    }

    void own(JsonNode mr, NavigableMap<Instant, String> timeline) {
        for (var month : months) month.addOwn(mr, timeline);
    }

    void review(JsonNode mr, Set<Instant> comments, Set<Instant> approvals) {
        for (var month : months) {
            boolean approved = approvals.stream().anyMatch(month::contains);
            if (approved || comments.stream().anyMatch(month::contains)) month.addReview(mr, approved);
        }
    }

    void warn(String message) {
        warnings.merge(message, 1, Integer::sum);
    }

    void publish(pt.workload.data.LocalDashboard target, Instant now) throws java.io.IOException {
        var data = new LinkedHashMap<String,Object>();
        months.forEach(m -> data.put(m.month(), m.requests));
        target.publish(user.username(), "gitlab", now, data, !warnings.isEmpty());
    }

    String render() {
        var output = new StringBuilder("\nGitLab · colaborador @").append(user.username())
                .append("\nGitLab · projetos consultados para colaboração · ")
                .append(String.join(", ", projects)).append('\n');
        warnings.forEach((warning, count) -> output.append("Dados parciais · ").append(warning)
                .append(" · ").append(count).append(" MR\n"));
        months.forEach(month -> output.append(month.render()));
        return output.toString();
    }

    static String repository(JsonNode mr) {
        String ref = mr.at("/references/full").asText();
        int delimiter = ref.lastIndexOf('!');
        return delimiter > 0 ? ref.substring(0, delimiter) : mr.path("project_id").asText();
    }
}
