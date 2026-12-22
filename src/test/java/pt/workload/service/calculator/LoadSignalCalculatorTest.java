package pt.workload.service.calculator;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pt.workload.model.summary.LoadSignalEnum;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoadSignalCalculatorTest {
    @ParameterizedTest
    @CsvSource({
            "0,   , false, 1, INSUFFICIENT_DATA",
            "0, -1, false, 1, INSUFFICIENT_DATA",
            "0,  0, false, 0, INSUFFICIENT_DATA",
            "4, 10, true,  1, INSUFFICIENT_DATA",
            "0, 10, false, 0, NO_TASKS",
            "4, 10, false, 1, LOW_ACTIVITY",
            "5, 10, false, 1, WITHIN_CAPACITY",
            "10, 10, false, 1, WITHIN_CAPACITY",
            "11, 10, false, 1, ABOVE_CAPACITY"
    })
    void classifiesWorkload(BigDecimal assigned, BigDecimal capacity, boolean unknownEffort,
                            int count, LoadSignalEnum expected) {
        assertEquals(expected, LoadSignalCalculator.calculate(assigned, capacity, unknownEffort, count));
    }
}
