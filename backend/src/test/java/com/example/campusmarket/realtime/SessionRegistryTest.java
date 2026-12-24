package com.example.campusmarket.realtime;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

class SessionRegistryTest {
    private static final Instant NOW = Instant.parse("2030-01-01T12:00:00Z");
    private final SessionRegistry registry = new SessionRegistry(Clock.fixed(NOW, ZoneOffset.UTC));
    private final UUID user = UUID.randomUUID();

    private static WebSocketSession session(String id) {
        WebSocketSession s = mock(WebSocketSession.class);
        when(s.getId()).thenReturn(id);
        when(s.isOpen()).thenReturn(true);
        return s;
    }

    @Test
    void heartbeatPingsLiveSessionsAndClosesExpiredLogins() throws IOException {
        WebSocketSession live = session("live");
        WebSocketSession expired = session("expired");
        registry.add(user, live, NOW.plusSeconds(1));
        registry.add(user, expired, NOW.minusSeconds(1));
        registry.heartbeat();
        verify(live).sendMessage(any(PingMessage.class));
        verify(live, never()).close(any());
        verify(expired).close(SessionRegistry.LOGIN_EXPIRED);
        verify(expired, never()).sendMessage(any());
    }

    @Test
    void oneBrokenConnectionDoesNotStopTheUsersOtherTabs() throws IOException {
        WebSocketSession broken = session("broken");
        WebSocketSession fine = session("fine");
        doThrow(new IOException("gone")).when(broken).sendMessage(any());
        doThrow(new IOException("gone")).when(broken).close(any(CloseStatus.class));
        registry.add(user, broken, NOW.plusSeconds(60));
        registry.add(user, fine, NOW.plusSeconds(60));
        registry.send(user, "hi");
        verify(fine).sendMessage(new TextMessage("hi"));
    }

    @Test
    void sendingToOneSessionSkipsTheOthersAndIgnoresUnknownOnes() throws IOException {
        WebSocketSession one = session("one");
        WebSocketSession two = session("two");
        registry.add(user, one, NOW.plusSeconds(60));
        registry.add(user, two, NOW.plusSeconds(60));
        registry.send(user, "one", "hi");
        registry.send(user, "gone", "hi");
        registry.send(UUID.randomUUID(), "one", "hi");
        verify(one).sendMessage(new TextMessage("hi"));
        verify(two, never()).sendMessage(any());
    }

    @Test
    void aRedisOutageDoesNotFailTheRequestThatAlreadyCommitted() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.convertAndSend(anyString(), any())).thenThrow(new RedisConnectionFailureException("down"));
        RealtimePublisher publisher = new RealtimePublisher(redis, new ObjectMapper());
        assertThatCode(() -> publisher.publish(new RealtimeEvent(Set.of(user), "t", "x"))).doesNotThrowAnyException();
    }
}
