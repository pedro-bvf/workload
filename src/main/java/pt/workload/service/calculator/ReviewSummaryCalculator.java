package pt.workload.service.calculator;

import pt.workload.model.activity.ReviewEntry;
import pt.workload.model.summary.ReviewSummary;

import java.util.List;

public final class ReviewSummaryCalculator {
    private ReviewSummaryCalculator() {}

    public static ReviewSummary calculate(List<ReviewEntry> reviews) {
        long distinct = reviews.stream().map(ReviewEntry::id).distinct().count();
        return new ReviewSummary(reviews, distinct);
    }
}
