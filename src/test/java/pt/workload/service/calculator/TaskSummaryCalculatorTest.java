package pt.workload.service.calculator;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import pt.workload.model.activity.TaskEntry;
import pt.workload.model.summary.LoadSignalEnum;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskSummaryCalculatorTest {
    private static final LocalDate CUTOFF = LocalDate.of(2026, 12, 21);

    @Test
    void includesCutoffDayAndIgnoresLaterCompletions() throws Exception {
        var tasks = new ObjectMapper().findAndRegisterModules().readValue("""
                [
                  {"completedDate":"2026-12-21","dueDate":"2026-12-21","effortHours":4},
                  {"completedDate":"2026-12-21","dueDate":"2026-12-20","effortHours":2},
                  {"completedDate":"2026-12-22","dueDate":"2026-12-21"},
                  {"dueDate":"2026-12-22"},
                  {"completedDate":"2026-12-20"}
                ]
                """, new TypeReference<List<TaskEntry>>() {});
        var summary = TaskSummaryCalculator.calculate(tasks, CUTOFF, BigDecimal.TEN);
        assertEquals(3, summary.completedTasks());
        assertEquals(1, summary.onTimeTasks());
        assertEquals(1, summary.overdueOpenTasks());
        assertEquals(BigDecimal.valueOf(6), summary.assignedHours());
        assertTrue(summary.hasUnknownEffort());
        assertEquals(LoadSignalEnum.INSUFFICIENT_DATA, summary.loadSignal());
    }
}
