package pt.workload.model.summary;

import java.util.List;

public record Dashboard(List<MonthlyWorkSummary> monthly, MonthlyWorkSummary detail) {}
