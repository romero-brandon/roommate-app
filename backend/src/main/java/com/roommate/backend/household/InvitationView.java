package com.roommate.backend.household;

import java.time.Instant;
import java.util.UUID;

public record InvitationView (UUID id, String code, Instant expiresAt) {}