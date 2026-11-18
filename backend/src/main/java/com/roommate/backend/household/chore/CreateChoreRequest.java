package com.roommate.backend.household.chore;

import com.roommate.backend.household.recurrence.RecurrenceFrequency;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record CreateChoreRequest(
        String name, String description, LocalDateTime dueDate, UUID assigneeId,
        RecurrenceFrequency recurrence, List<UUID> rotationMemberIds) {

    public CreateChoreRequest(String name, String description, LocalDateTime dueDate, UUID assigneeId) {
        this(name, description, dueDate, assigneeId, null, null);
    }
}
