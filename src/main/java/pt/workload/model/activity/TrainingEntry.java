package pt.workload.model.activity;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TrainingEntry(
        String id,
        String title,
        LocalDate date,
        BigDecimal hours
) {}
