package com.roommate.backend.household.recurrence;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

public final class RecurrenceCalculator {
    private RecurrenceCalculator() {}

    static LocalDateTime period(LocalDateTime anchor, RecurrenceFrequency frequency, int period) {
        // count from the original date so a short month doesn't shift later due dates
        return switch (frequency) {
            case DAILY -> anchor.plusDays(period);
            case WEEKLY -> anchor.plusWeeks(period);
            case BIWEEKLY -> anchor.plusWeeks(2L * period);
            case MONTHLY -> anchor.plusMonths(period); 
            case NONE -> throw new IllegalArgumentException("A one-time chore has no recurrence period");
        };
    }

    public static Instant instant(LocalDateTime localTime, ZoneId zone) {
        var rules = zone.getRules();
        var offsets = rules.getValidOffsets(localTime);
        if (offsets.isEmpty()) {
            // during a clock jump, use the first instant after the gap
            return rules.getTransition(localTime).getInstant();
        }
        // when the clock repeats an hour, use the earlier occurrence of that time
        return localTime.toInstant(offsets.getFirst());
    }
}
