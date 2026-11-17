package com.roommate.backend.household;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ChoreResponse(
        UUID id,
        String name,
        String description,
        OffsetDateTime dueDate,
        String assigneeName,
        OffsetDateTime completedAt) {}
