package pt.workload.integration.jira;

import pt.workload.integration.ReportPeriod;
import java.time.ZoneId;
import java.util.Set;
import java.util.TreeSet;

record JiraReportSettings(ReportPeriod period, ZoneId zone, String sprint, String effort,
                          Set<String> done, Set<String> waiting) {
    JiraReportSettings {
        done = insensitive(done);
        waiting = insensitive(waiting);
    }

    private static Set<String> insensitive(Set<String> names) {
        var set = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        set.addAll(names);
        return set;
    }
}
