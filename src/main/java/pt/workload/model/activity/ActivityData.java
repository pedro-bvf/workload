package pt.workload.model.activity;

import java.util.List;

public record ActivityData(
        List<TaskEntry> tasks,
        List<ReviewEntry> reviews,
        List<TrainingEntry> training
) {
    public ActivityData {
        tasks = List.copyOf(tasks);
        reviews = List.copyOf(reviews);
        training = List.copyOf(training);
    }
}
