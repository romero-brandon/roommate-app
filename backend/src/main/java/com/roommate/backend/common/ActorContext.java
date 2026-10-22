package com.roommate.backend.common;

import java.util.UUID;

/** Identifies the user from the authenticated session, never from request-body data. */
public record ActorContext(UUID userId) {}
