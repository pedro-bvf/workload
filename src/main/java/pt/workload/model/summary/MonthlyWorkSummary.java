package pt.workload.model.summary;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import java.time.LocalDate;
import java.time.YearMonth;

public record MonthlyWorkSummary(
        YearMonth month,
        LocalDate cutoff,
        @JsonUnwrapped TaskSummary taskSummary,
        @JsonUnwrapped ReviewSummary reviewSummary,
        @JsonUnwrapped TrainingSummary trainingSummary
) {}
