package com.example.campusmarket.auth;

import com.example.campusmarket.common.ApiException;
import com.example.campusmarket.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Counts failed logins per account in Redis, so the limit holds across API instances.
 *
 * <p>Known trade-offs: someone can lock another person out for one window by failing on purpose, and one password
 * tried against many accounts is not caught. If Redis is down we log and allow the attempt (fail open), because
 * BCrypt still makes each guess slow and nobody could log in otherwise.
 */
@Component
class LoginLimiter {
    private static final Logger log = LoggerFactory.getLogger(LoginLimiter.class);

    /** INCR and EXPIRE in one step; done separately, a crash in between would leave a counter that never expires. */
    private static final RedisScript<Long> COUNT_FAILURE = RedisScript.of("""
            local n = redis.call('INCR', KEYS[1])
            if n == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
            return n
            """, Long.class);

    private final StringRedisTemplate redis;
    private final AppProperties.LoginLimit limit;

    LoginLimiter(StringRedisTemplate redis, AppProperties props) {
        this.redis = redis;
        this.limit = props.loginLimit();
    }

    void checkAllowed(String email) {
        String count;
        try {
            count = redis.opsForValue().get(key(email));
        } catch (DataAccessException e) {
            log.warn("Login limiter unavailable, allowing attempt: {}", e.getClass().getSimpleName());
            return;
        }
        if (count != null && Long.parseLong(count) >= limit.maxFailures()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_attempts",
                    "Too many failed logins for this account. Try again in " + limit.window().toMinutes() + " minutes.");
        }
    }

    void recordFailure(String email) {
        try {
            redis.execute(COUNT_FAILURE, List.of(key(email)), String.valueOf(limit.window().toMillis()));
        } catch (DataAccessException e) {
            log.warn("Login limiter unavailable, failure not counted: {}", e.getClass().getSimpleName());
        }
    }

    void reset(String email) {
        try {
            redis.delete(key(email));
        } catch (DataAccessException e) {
            log.warn("Login limiter unavailable, counter not reset: {}", e.getClass().getSimpleName());
        }
    }

    /** Hashed so that email addresses do not appear in Redis keys. */
    private static String key(String email) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(email.getBytes(StandardCharsets.UTF_8));
            return "login:fail:" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
