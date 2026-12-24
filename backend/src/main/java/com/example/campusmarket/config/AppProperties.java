package com.example.campusmarket.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Typed, validated configuration. Invalid or missing security settings stop the app from starting. */
@Validated
@ConfigurationProperties("campusmarket")
public record AppProperties(
        @NotBlank String allowedEmailDomain,
        @Min(4) @Max(16) int bcryptStrength,
        @Valid @NotNull Jwt jwt,
        @Valid @NotNull LoginLimit loginLimit,
        @Valid @NotNull Realtime realtime) {

    public record Jwt(
            @NotBlank String secret,
            @NotBlank String issuer,
            @NotBlank String audience,
            @NotNull Duration ttl) {

        @AssertTrue(message = "JWT secret must be at least 32 bytes for HS256")
        public boolean isSecretLongEnough() {
            return secret != null && secret.getBytes(StandardCharsets.UTF_8).length >= 32;
        }

        /** Keeps the secret out of logs if this record is ever printed. */
        @Override
        public String toString() {
            return "Jwt[issuer=" + issuer + ", audience=" + audience + ", ttl=" + ttl + ", secret=***]";
        }
    }

    public record LoginLimit(@Min(1) int maxFailures, @NotNull Duration window) {}

    public record Realtime(@NotEmpty List<String> allowedOrigins, @NotNull Duration ticketTtl) {}
}
