package pt.workload.service;

import org.springframework.stereotype.Service;
import pt.workload.data.DemoActivityRepository;
import pt.workload.model.summary.MonthlyWorkSummary;
import pt.workload.service.calculator.ReviewSummaryCalculator;
import pt.workload.service.calculator.TaskSummaryCalculator;
import pt.workload.service.calculator.TrainingSummaryCalculator;

import java.time.YearMonth;

@Service
public class MonthlyWorkSummaryService {
    private final DemoActivityRepository activities;

    public MonthlyWorkSummaryService(DemoActivityRepository activities) {
        this.activities = activities;
    }

    public MonthlyWorkSummary summarize(YearMonth month) {
        var cutoff = activities.cutoff(month);
        var activity = activities.findByMonth(month);
        var capacity = activities.capacityHours(month);

        return new MonthlyWorkSummary(month, cutoff,
                TaskSummaryCalculator.calculate(activity.tasks(), cutoff, capacity),
                ReviewSummaryCalculator.calculate(activity.reviews()),
                TrainingSummaryCalculator.calculate(activity.training()));
    }
}
