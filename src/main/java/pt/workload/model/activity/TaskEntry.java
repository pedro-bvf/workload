package pt.workload.model.activity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record TaskEntry(
        String id,
        String title,
        LocalDate date,
        BigDecimal effortHours,
        LocalDate dueDate,
        LocalDate completedDate,
        String category,
        String application,
        String blocker,
        String mergeRequest,
        LocalDate mergedDate,
        LocalDate startedDate,
        LocalDate testingDate,
        LocalDate closedDate,
        MergeRequestInfo mr,
        String priority,
        List<String> labels
) {}
