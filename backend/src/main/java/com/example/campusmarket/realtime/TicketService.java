package com.example.campusmarket.realtime;

import com.example.campusmarket.auth.CurrentUser;
import com.example.campusmarket.config.AppProperties;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Browsers cannot set an Authorization header on a WebSocket handshake, and a JWT in the URL would end up in access
 * logs. A ticket can go in the URL because it works once, for seconds, and only opens a socket.
 */
@Service
class TicketService {
    private static final String PREFIX = "ws:ticket:";
    private final SecureRandom random = new SecureRandom();
    private final StringRedisTemplate redis;
    private final AppProperties.Realtime props;

    TicketService(StringRedisTemplate redis, AppProperties props) {
        this.redis = redis;
        this.props = props.realtime();
    }

    String issue(CurrentUser user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redis.opsForValue().set(PREFIX + ticket, user.id() + "|" + user.tokenExpiresAt().getEpochSecond(),
                props.ticketTtl());
        return ticket;
    }

    /** GETDEL is atomic, so two connections racing with the same ticket cannot both get in. */
    Optional<CurrentUser> redeem(String ticket) {
        if (ticket == null || ticket.isBlank() || ticket.length() > 64) {
            return Optional.empty();
        }
        return Optional.ofNullable(redis.opsForValue().getAndDelete(PREFIX + ticket)).map(v -> {
            String[] parts = v.split("\\|");
            return new CurrentUser(UUID.fromString(parts[0]), Instant.ofEpochSecond(Long.parseLong(parts[1])));
        });
    }
}
