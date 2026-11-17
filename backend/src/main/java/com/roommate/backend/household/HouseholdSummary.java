package com.roommate.backend.household;

import java.util.UUID;

public record HouseholdSummary (UUID id, String name, String timeZone, String role) {}
