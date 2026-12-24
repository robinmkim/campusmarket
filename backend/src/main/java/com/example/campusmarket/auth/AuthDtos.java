package com.example.campusmarket.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record SignupRequest(
            @NotBlank(message = "Enter your campus email") @Email(message = "Enter a valid email address")
            @Size(max = 254, message = "Email is too long") String email,
            @NotBlank(message = "Enter a display name") @Size(max = 60, message = "Use 60 characters or fewer")
            String displayName,
            @NotBlank(message = "Choose a password") @Size(min = 10, max = 72, message = "Use 10 to 72 characters")
            String password) {
        @Override
        public String toString() {
            return "SignupRequest[***]";
        }
    }

    public record LoginRequest(
            @NotBlank(message = "Enter your campus email") @Size(max = 254, message = "Email is too long") String email,
            @NotBlank(message = "Enter your password") @Size(max = 72, message = "Password is too long")
            String password) {
        @Override
        public String toString() {
            return "LoginRequest[***]";
        }
    }

    /** Email is included only because this describes the caller to themselves. */
    public record MeResponse(UUID id, String email, String displayName) {
        static MeResponse of(User u) {
            return new MeResponse(u.getId(), u.getEmail(), u.getDisplayName());
        }
    }

    public record AuthResponse(String accessToken, String tokenType, Instant expiresAt, MeResponse user) {}
}
