package pt.workload.service.calculator;

import pt.workload.model.summary.LoadSignalEnum;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class LoadSignalCalculator {
    private static final BigDecimal LOW_ACTIVITY_THRESHOLD = new BigDecimal("0.5");

    private LoadSignalCalculator() {}

    static LoadSignalEnum calculate(BigDecimal assigned, BigDecimal capacity, boolean unknownEffort, int taskCount) {
        if (capacity == null || capacity.signum() <= 0 || unknownEffort) {
            return LoadSignalEnum.INSUFFICIENT_DATA;
        }
        if (taskCount == 0) {
            return LoadSignalEnum.NO_TASKS;
        }
        var ratio = assigned.divide(capacity, 4, RoundingMode.HALF_UP);
        if (ratio.compareTo(BigDecimal.ONE) > 0) {
            return LoadSignalEnum.ABOVE_CAPACITY;
        }
        if (ratio.compareTo(LOW_ACTIVITY_THRESHOLD) < 0) {
            return LoadSignalEnum.LOW_ACTIVITY;
        }
        return LoadSignalEnum.WITHIN_CAPACITY;
    }
}
