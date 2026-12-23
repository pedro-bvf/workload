package pt.workload.integration.gitlab;

import pt.workload.integration.ReportPeriod;
import com.fasterxml.jackson.databind.JsonNode;
import pt.workload.integration.gitlab.model.GitLabUser;

import pt.workload.integration.sync.SyncStore;
import java.io.IOException;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

final class GitLabBatch {
    private final GitLabClient client;
    private final GitLabSync sync;
    private final ReportPeriod period;
    private final ZoneId zone;
    private final Instant start;
    private final Instant end;
    private final int parallelism;

    GitLabBatch(GitLabClient client, ReportPeriod period, ZoneId zone, Instant now, int parallelism) {
        this(client, period, zone, now, parallelism, null);
    }

    GitLabBatch(GitLabClient client, ReportPeriod period, ZoneId zone, Instant now, int parallelism, SyncStore store) {
        this.client = client;
        this.sync = new GitLabSync(client, store);
        this.period = period;
        this.zone = zone;
        start = period.start(zone);
        end = period.cutoff(zone, now);
        if (parallelism < 1 || parallelism > 8) throw new IllegalArgumentException("Paralelismo entre 1 e 8");
        this.parallelism = parallelism;
    }

    String collect(Collection<GitLabUser> users, String configuredProjects) throws IOException, InterruptedException {
        return collect(users, configuredProjects, null);
    }

    String collect(Collection<GitLabUser> users, String configuredProjects, pt.workload.data.LocalDashboard dashboard)
            throws IOException, InterruptedException {
        var reports = new LinkedHashMap<Long, GitLabActivityReport>();
        var projects = new TreeMap<String, List<GitLabActivityReport>>();
        var requests = new LinkedHashMap<String, GitLabRequest>();
        for (var user : users) {
            if (reports.containsKey(user.id())) continue;
            var report = new GitLabActivityReport(user, configuredProjects, period.first(), zone, end);
            reports.put(user.id(), report);
            for (var mr : client.authoredRequests(user.id(), start, end)) {
                if (mr.at("/author/id").asLong() != user.id()) continue;
                report.projects().add(GitLabActivityReport.repository(mr));
                request(requests, mr).owner(report);
            }
            for (String project : report.projects()) {
                projects.computeIfAbsent(project, ignored -> new ArrayList<>()).add(report);
            }
        }
        for (var project : projects.entrySet()) {
            for (var mr : client.projectRequests(project.getKey(), start, end)) {
                for (var report : project.getValue()) {
                    if (mr.at("/author/id").asLong() != report.userId()) request(requests, mr).reviewer(report);
                }
            }
        }
        load(requests.values());
        if (dashboard != null) {
            var now = Instant.now();
            for (var report : reports.values()) report.publish(dashboard, now);
        }
        var output = new StringBuilder();
        reports.values().forEach(report -> output.append(report.render()));
        return output.toString();
    }

    private GitLabRequest request(Map<String, GitLabRequest> requests, JsonNode mr) {
        String key = mr.path("project_id").asText() + "!" + mr.path("iid").asText();
        return requests.computeIfAbsent(key, ignored -> new GitLabRequest(sync, mr, start, end));
    }

    // Os pedidos correm em paralelo. Só a thread principal altera os relatórios, pela ordem original.
    private void load(Collection<GitLabRequest> requests) throws IOException, InterruptedException {
        var pending = new ArrayDeque<Future<Runnable>>();
        try (var pool = Executors.newFixedThreadPool(parallelism)) {
            try {
                for (var request : requests) {
                    pending.add(pool.submit(request::load));
                    if (pending.size() >= parallelism * 2) pending.remove().get().run();
                }
                while (!pending.isEmpty()) pending.remove().get().run();
            } catch (ExecutionException e) {
                if (e.getCause() instanceof IOException io) throw io;
                if (e.getCause() instanceof InterruptedException interrupted) throw interrupted;
                if (e.getCause() instanceof Error error) throw error;
                throw new IllegalStateException("Falha na recolha GitLab", e.getCause());
            } finally {
                pool.shutdownNow();
            }
        }
    }
}
