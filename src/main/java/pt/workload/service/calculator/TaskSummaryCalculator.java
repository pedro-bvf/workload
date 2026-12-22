package pt.workload.service.calculator;

import pt.workload.model.activity.TaskEntry;
import pt.workload.model.summary.TaskSummary;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class TaskSummaryCalculator {
    private TaskSummaryCalculator() {}

    public static TaskSummary calculate(List<TaskEntry> tasks, LocalDate cutoff, BigDecimal capacity) {
        long completed = 0;
        long onTime = 0;
        long overdue = 0;
        var assigned = BigDecimal.ZERO;
        boolean unknownEffort = false;

        for (var task : tasks) {
            if (task.effortHours() == null) {
                unknownEffort = true;
            } else {
                assigned = assigned.add(task.effortHours());
            }

            var completion = task.completedDate();
            var due = task.dueDate();
            if (completion != null && !completion.isAfter(cutoff)) {
                completed++;
                if (due != null && !completion.isAfter(due)) {
                    onTime++;
                }
            } else if (due != null && !due.isAfter(cutoff)) {
                overdue++;
            }
        }

        var signal = LoadSignalCalculator.calculate(assigned, capacity, unknownEffort, tasks.size());
        return new TaskSummary(tasks, completed, onTime, overdue, capacity, assigned, unknownEffort, signal);
    }
}
