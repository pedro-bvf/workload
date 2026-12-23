package pt.workload.integration;

import java.time.*;

public record ReportPeriod(YearMonth first, YearMonth until) {
    public static ReportPeriod select(String year, String quarterlyStart, ZoneId zone, Instant now) {
        if (year.isBlank()) return quarter(YearMonth.parse(quarterlyStart));
        if (!year.matches("[1-9][0-9]{3}") || Integer.parseInt(year) > now.atZone(zone).getYear()) {
            throw new IllegalArgumentException("Indica o ano atual ou um ano anterior");
        }
        var january = YearMonth.of(Integer.parseInt(year), 1);
        return new ReportPeriod(january, january.plusYears(1));
    }

    public static ReportPeriod quarter(YearMonth first) {
        return new ReportPeriod(first, first.plusMonths(3));
    }

    public Instant start(ZoneId zone) {
        return first.atDay(1).atStartOfDay(zone).toInstant();
    }

    public Instant cutoff(ZoneId zone, Instant now) {
        if (!start(zone).isBefore(now)) throw new IllegalArgumentException("O período ainda não começou");
        Instant end = until.atDay(1).atStartOfDay(zone).toInstant();
        return end.isAfter(now) ? now : end;
    }
}
