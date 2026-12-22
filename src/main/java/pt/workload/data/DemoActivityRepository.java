package pt.workload.data;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Repository;
import pt.workload.model.activity.ActivityData;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@Repository
public class DemoActivityRepository {
    private static final LocalDate DEMO_DATE = LocalDate.of(2026, 12, 21);
    private static final List<Integer> CAPACITY = List.of(112, 112, 112, 112, 112, 104, 96, 80, 112, 120, 120, 96);

    private final ActivityData activity;

    public DemoActivityRepository(ObjectMapper mapper) throws IOException {
        try (var input = new ClassPathResource("demo/activity.json").getInputStream()) {
            activity = mapper.readValue(input, ActivityData.class);
        }
    }

    public LocalDate cutoff(YearMonth month) {
        return month.equals(YearMonth.from(DEMO_DATE)) ? DEMO_DATE : month.atEndOfMonth();
    }

    public BigDecimal capacityHours(YearMonth month) {
        return BigDecimal.valueOf(CAPACITY.get(month.getMonthValue() - 1));
    }

    public ActivityData findByMonth(YearMonth month) {
        return new ActivityData(
                activity.tasks().stream().filter(task -> month.equals(YearMonth.from(task.date()))).toList(),
                activity.reviews().stream().filter(review -> month.equals(YearMonth.from(review.date()))).toList(),
                activity.training().stream().filter(course -> month.equals(YearMonth.from(course.date()))).toList()
        );
    }
}
