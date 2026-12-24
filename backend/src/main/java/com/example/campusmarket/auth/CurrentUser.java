package com.example.campusmarket.auth;

import java.time.Instant;
import java.util.UUID;

/** The authenticated caller, taken from a verified JWT and never from request input. */
public record CurrentUser(UUID id, Instant tokenExpiresAt) {}
