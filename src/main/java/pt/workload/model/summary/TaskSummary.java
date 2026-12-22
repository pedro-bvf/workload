package pt.workload.model.summary;

import pt.workload.model.activity.TaskEntry;

import java.math.BigDecimal;
import java.util.List;

public record TaskSummary(
        List<TaskEntry> tasks,
        long completedTasks,
        long onTimeTasks,
        long overdueOpenTasks,
        BigDecimal capacityHours,
        BigDecimal assignedHours,
        boolean hasUnknownEffort,
        LoadSignalEnum loadSignal
) {}
