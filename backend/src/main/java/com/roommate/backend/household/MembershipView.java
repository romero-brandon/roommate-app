package com.roommate.backend.household;

import java.time.Instant;
import java.util.UUID;

public record MembershipView(UUID id, String username, String role, Instant joinedAt, int version) {}
