package pt.workload.service.calculator;

import pt.workload.model.activity.TrainingEntry;
import pt.workload.model.summary.TrainingSummary;

import java.math.BigDecimal;
import java.util.List;

public final class TrainingSummaryCalculator {
    private TrainingSummaryCalculator() {}

    public static TrainingSummary calculate(List<TrainingEntry> training) {
        var knownHours = BigDecimal.ZERO;
        boolean unknownHours = false;
        for (var entry : training) {
            if (entry.hours() == null) {
                unknownHours = true;
            } else {
                knownHours = knownHours.add(entry.hours());
            }
        }
        return new TrainingSummary(training, knownHours, unknownHours);
    }
}
