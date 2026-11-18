package com.roommate.backend.household.recurrence;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

public final class RecurrenceCalculator {
    private RecurrenceCalculator() {}

    static LocalDateTime period(LocalDateTime anchor, RecurrenceFrequency frequency, int period) {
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
            return rules.getTransition(localTime).getInstant();
        }
        return localTime.toInstant(offsets.getFirst());
    }
}
