package pt.workload.service.calculator;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import pt.workload.model.activity.ReviewEntry;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReviewSummaryCalculatorTest {
    @Test
    void countsDistinctIdsAndKeepsAllReviewRounds() throws Exception {
        var reviews = new ObjectMapper().readValue("""
                [{"id":"PR-1"}, {"id":"PR-2"}, {"id":"PR-1"}]
                """, new TypeReference<List<ReviewEntry>>() {});

        var summary = ReviewSummaryCalculator.calculate(reviews);

        assertEquals(2, summary.reviewCount());
        assertEquals(reviews, summary.reviews());
    }

    @Test
    void returnsZeroWhenThereAreNoReviews() {
        assertEquals(0, ReviewSummaryCalculator.calculate(List.of()).reviewCount());
    }
}
