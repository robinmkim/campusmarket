package com.example.campusmarket.realtime;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

/** WebSocket sessions open on this instance. One user may have several tabs or devices. */
@Component
class SessionRegistry {
    static final CloseStatus LOGIN_EXPIRED = new CloseStatus(4401, "login expired");
    private static final Logger log = LoggerFactory.getLogger(SessionRegistry.class);

    private record Entry(WebSocketSession session, Instant expiresAt) {}

    private final Map<UUID, Map<String, Entry>> byUser = new ConcurrentHashMap<>();
    private final Clock clock;

    SessionRegistry(Clock clock) {
        this.clock = clock;
    }

    void add(UUID userId, WebSocketSession raw, Instant expiresAt) {
        // Raw sessions cannot be written from two threads at once. The decorator queues writes and drops a client
        // that falls more than 5 seconds or 64 KB behind, so one slow reader cannot exhaust memory.
        WebSocketSession session = new ConcurrentWebSocketSessionDecorator(raw, 5_000, 64 * 1024);
        byUser.compute(userId, (id, sessions) -> {
            Map<String, Entry> next = sessions == null ? new ConcurrentHashMap<>() : sessions;
            next.put(raw.getId(), new Entry(session, expiresAt));
            return next;
        });
    }

    void remove(UUID userId, String sessionId) {
        byUser.computeIfPresent(userId, (id, sessions) -> {
            sessions.remove(sessionId);
            return sessions.isEmpty() ? null : sessions;
        });
    }

    void send(UUID userId, String text) {
        for (Entry e : byUser.getOrDefault(userId, Map.of()).values()) {
            write(e.session(), new TextMessage(text));
        }
    }

    /** Sends to one session only, through the same queue as everything else. */
    void send(UUID userId, String sessionId, String text) {
        Entry entry = byUser.getOrDefault(userId, Map.of()).get(sessionId);
        if (entry != null) {
            write(entry.session(), new TextMessage(text));
        }
    }

    Set<UUID> connectedUsers() {
        return Set.copyOf(byUser.keySet());
    }

    /** Pings keep idle connections alive through proxies; also ends sessions whose login has expired. */
    @Scheduled(fixedDelay = 25_000)
    void heartbeat() {
        Instant now = clock.instant();
        byUser.values().forEach(sessions -> sessions.values().forEach(e -> {
            if (now.isAfter(e.expiresAt())) {
                close(e.session(), LOGIN_EXPIRED);
            } else {
                write(e.session(), new PingMessage());
            }
        }));
    }

    private void write(WebSocketSession session, WebSocketMessage<?> message) {
        try {
            if (session.isOpen()) {
                session.sendMessage(message);
            }
        } catch (IOException | RuntimeException e) {
            log.debug("Closing WebSocket {} after failed write: {}", session.getId(), e.toString());
            close(session, CloseStatus.SESSION_NOT_RELIABLE);
        }
    }

    private static void close(WebSocketSession session, CloseStatus status) {
        try {
            session.close(status);
        } catch (IOException | RuntimeException e) {
            log.debug("WebSocket {} was already gone", session.getId());
        }
    }
}
