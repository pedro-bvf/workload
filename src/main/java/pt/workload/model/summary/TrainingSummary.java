package pt.workload.model.summary;

import pt.workload.model.activity.TrainingEntry;

import java.math.BigDecimal;
import java.util.List;

public record TrainingSummary(
        List<TrainingEntry> training,
        BigDecimal knownTrainingHours,
        boolean hasUnknownTrainingHours
) {}
