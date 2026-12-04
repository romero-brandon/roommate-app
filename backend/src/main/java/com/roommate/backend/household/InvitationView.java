package com.roommate.backend.household;

import java.time.Instant;
import java.util.UUID;

// Code is the plain invite code, only returned at creation
public record InvitationView (UUID id, String code, Instant expiresAt) {}