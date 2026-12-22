package pt.workload.service.calculator;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import pt.workload.model.activity.TrainingEntry;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TrainingSummaryCalculatorTest {
    @Test
    void sumsKnownHoursAndFlagsMissingDurations() throws Exception {
        var training = new ObjectMapper().readValue("""
                [{"hours":1.5}, {"hours":null}, {"hours":2}]
                """, new TypeReference<List<TrainingEntry>>() {});

        var summary = TrainingSummaryCalculator.calculate(training);

        assertEquals(new BigDecimal("3.5"), summary.knownTrainingHours());
        assertTrue(summary.hasUnknownTrainingHours());
        assertEquals(training, summary.training());
    }

    @Test
    void emptyMonthHasZeroHoursAndNoMissingDurations() {
        var summary = TrainingSummaryCalculator.calculate(List.of());

        assertEquals(BigDecimal.ZERO, summary.knownTrainingHours());
        assertFalse(summary.hasUnknownTrainingHours());
    }
}
