package com.roommate.backend.household.chore;

import com.roommate.backend.household.recurrence.RecurrenceFrequency;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

// the due date is entered in the household's local time
public record CreateChoreRequest(
        String name, String description, LocalDateTime dueDate, UUID assigneeId,
        RecurrenceFrequency recurrence, List<UUID> rotationMemberIds) {

    // callers creating a one-time chore can leave the rotation fields out
    public CreateChoreRequest(String name, String description, LocalDateTime dueDate, UUID assigneeId) {
        this(name, description, dueDate, assigneeId, null, null);
    }
}
