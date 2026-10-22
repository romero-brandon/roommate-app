package com.roommate.backend.household;

import java.time.Instant;
import java.util.UUID;

public record HouseholdView(UUID id, String name, String timeZone, Instant createdAt) {}
