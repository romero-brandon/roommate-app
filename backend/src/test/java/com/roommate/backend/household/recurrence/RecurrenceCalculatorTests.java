package com.roommate.backend.household.recurrence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class RecurrenceCalculatorTests {
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");

    @Test
    void ro5MonthlyKeepsTheOriginalDayAfterAShortMonth() {
        var anchor = LocalDateTime.parse("2027-01-31T09:00");
        assertEquals(LocalDateTime.parse("2027-02-28T09:00"),
                RecurrenceCalculator.period(anchor, RecurrenceFrequency.MONTHLY, 1));
        assertEquals(LocalDateTime.parse("2027-03-31T09:00"),
                RecurrenceCalculator.period(anchor, RecurrenceFrequency.MONTHLY, 2));
    }

    @Test
    void resolvesDaylightSavingGapsAndOverlaps() {
        assertEquals(Instant.parse("2027-03-14T07:00:00Z"),
                RecurrenceCalculator.instant(LocalDateTime.parse("2027-03-14T02:30"), NEW_YORK));
        assertEquals(Instant.parse("2027-11-07T05:30:00Z"),
                RecurrenceCalculator.instant(LocalDateTime.parse("2027-11-07T01:30"), NEW_YORK));
    }
}
