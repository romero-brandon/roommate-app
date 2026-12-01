package com.roommate.backend.household.message;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record MessageView(
        UUID id,
        String authorName,
        String body,
        Instant createdAt,
        boolean pinned,
        LocalDate awayStart,
        LocalDate awayEnd) {}
