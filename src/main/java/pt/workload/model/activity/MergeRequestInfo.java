package pt.workload.model.activity;

import java.time.LocalDate;

public record MergeRequestInfo(
        LocalDate created,
        LocalDate closed,
        String pipeline,
        Integer approvals,
        String jiraKey,
        boolean approved
) {}
