package com.example.campusmarket.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends events to every API instance through Redis Pub/Sub, but only once the database transaction has committed, so
 * nobody is told about something that was then rolled back.
 *
 * <p>Delivery is at most once. If Redis is down, or the process dies between commit and publish, the live update is
 * lost while the row in PostgreSQL is not. Clients re-read history when they reconnect.
 */
@Component
class RealtimePublisher {
    static final String CHANNEL = "campusmarket:events";
    private static final Logger log = LoggerFactory.getLogger(RealtimePublisher.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    RealtimePublisher(StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void publish(RealtimeEvent event) {
        try {
            redis.convertAndSend(CHANNEL, json.writeValueAsString(event));
        } catch (DataAccessException | JsonProcessingException e) {
            // The write is already committed; failing the request now would make the client retry and duplicate it.
            log.warn("Live update {} not published: {}", event.type(), e.getClass().getSimpleName());
        }
    }
}
