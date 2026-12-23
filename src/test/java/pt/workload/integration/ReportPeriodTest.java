package pt.workload.integration;

import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ReportPeriodTest {
    @Test
    void stopsAtCurrentInstantAndRejectsFutureYears() {
        var zone = ZoneId.of("Europe/Lisbon");
        var now = Instant.parse("2026-06-30T23:15:00Z");
        var period = ReportPeriod.select("2026", "", zone, now);
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), period.start(zone));
        assertEquals(now, period.cutoff(zone, now));
        assertThrows(IllegalArgumentException.class, () -> ReportPeriod.select("2027", "", zone, now));
    }

    @Test
    void normalizesAndDeduplicatesUsers() {
        assertEquals(List.of("ana", "rui"), List.copyOf(Collaborators.select("", "Ana, rui,ana")));
        assertThrows(IllegalArgumentException.class, () -> Collaborators.select("", "ana,,rui"));
        assertThrows(IllegalArgumentException.class, () -> Collaborators.select("ana", "rui"));
    }
}
