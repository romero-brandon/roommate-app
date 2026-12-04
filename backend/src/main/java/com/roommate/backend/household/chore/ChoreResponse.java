package com.roommate.backend.household.chore;

import com.roommate.backend.household.recurrence.RecurrenceFrequency;
import java.time.OffsetDateTime;
import java.util.UUID;

// the response carries both ids so clients can act on the series or a single occurrence
public record ChoreResponse(
        UUID id, UUID occurrenceId, String name, String description, OffsetDateTime dueDate,
        String assigneeName, UUID assigneeId, UUID creatorId, OffsetDateTime completedAt,
        OffsetDateTime canceledAt, String status, int version, RecurrenceFrequency recurrence,
        boolean rotationPaused, boolean seriesCanceled, boolean undoAvailable) {}
