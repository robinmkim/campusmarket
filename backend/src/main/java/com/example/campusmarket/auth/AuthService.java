package com.example.campusmarket.auth;

import com.example.campusmarket.auth.AuthDtos.AuthResponse;
import com.example.campusmarket.auth.AuthDtos.LoginRequest;
import com.example.campusmarket.auth.AuthDtos.MeResponse;
import com.example.campusmarket.auth.AuthDtos.SignupRequest;
import com.example.campusmarket.common.ApiException;
import com.example.campusmarket.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final LoginLimiter limiter;
    private final AppProperties props;
    private final Clock clock;
    private final String decoyHash;

    AuthService(UserRepository users, PasswordEncoder passwords, TokenService tokens, LoginLimiter limiter,
            AppProperties props, Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.limiter = limiter;
        this.props = props;
        this.clock = clock;
        this.decoyHash = passwords.encode(UUID.randomUUID().toString());
    }

    // Deliberately not @Transactional: BCrypt takes tens of milliseconds and must not hold a pooled connection.
    public AuthResponse signup(SignupRequest req) {
        String email = normalize(req.email());
        if (!email.endsWith("@" + props.allowedEmailDomain())) {
            throw ApiException.badRequest("email_domain",
                    "Use your @" + props.allowedEmailDomain() + " email address.");
        }
        if (req.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            // BCrypt only reads 72 bytes; accented or emoji characters use several bytes each.
            throw ApiException.badRequest("password_too_long", "That password is too long. Use fewer characters.");
        }
        if (users.existsByEmail(email)) {
            throw emailTaken();
        }
        User user = new User(email, req.displayName().strip(), passwords.encode(req.password()), clock.instant());
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw emailTaken(); // two signups raced; the unique index decided
        }
        return respond(user);
    }

    public AuthResponse login(LoginRequest req) {
        String email = normalize(req.email());
        limiter.checkAllowed(email);
        Optional<User> user = users.findByEmail(email);
        // Hash even when the account does not exist, so response time does not reveal which emails are registered.
        boolean matches = passwords.matches(req.password(), user.map(User::getPasswordHash).orElse(decoyHash));
        if (user.isEmpty() || !matches) {
            limiter.recordFailure(email);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "bad_credentials", "That email and password do not match.");
        }
        limiter.reset(email);
        return respond(user.get());
    }

    public MeResponse me(CurrentUser me) {
        return users.findById(me.id()).map(MeResponse::of).orElseThrow(() -> ApiException.notFound("Account"));
    }

    private AuthResponse respond(User user) {
        TokenService.IssuedToken token = tokens.issue(user.getId());
        return new AuthResponse(token.value(), "Bearer", token.expiresAt(), MeResponse.of(user));
    }

    private static ApiException emailTaken() {
        return ApiException.conflict("email_taken", "An account with that email already exists. Log in instead.");
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
