package com.roommate.backend.household;

import java.time.LocalDateTime;
import java.util.UUID;

public record CreateChoreRequest(String name, String description, LocalDateTime dueDate, UUID assigneeId) {}
