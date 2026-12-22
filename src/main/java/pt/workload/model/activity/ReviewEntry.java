package pt.workload.model.activity;

import java.time.LocalDate;

public record ReviewEntry(
        String id,
        String title,
        LocalDate date,
        String application,
        String mergeRequest,
        LocalDate mergedDate,
        MergeRequestInfo mr
) {}
