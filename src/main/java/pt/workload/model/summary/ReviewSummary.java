package pt.workload.model.summary;

import pt.workload.model.activity.ReviewEntry;

import java.util.List;

public record ReviewSummary(List<ReviewEntry> reviews, long reviewCount) {}
