package com.example.campusmarket.realtime;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

/** Receives every event on every instance and passes it to whichever recipients are connected to this one. */
@Component
class RealtimeSubscriber implements MessageListener {
    private static final Logger log = LoggerFactory.getLogger(RealtimeSubscriber.class);
    private final ObjectMapper json;
    private final SessionRegistry sessions;

    RealtimeSubscriber(ObjectMapper json, SessionRegistry sessions) {
        this.json = json;
        this.sessions = sessions;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            JsonNode event = json.readTree(message.getBody());
            ObjectNode frame = json.createObjectNode();
            frame.set("type", event.get("type"));
            frame.set("data", event.get("data"));
            String text = json.writeValueAsString(frame);
            for (JsonNode recipient : event.get("recipients")) {
                sessions.send(UUID.fromString(recipient.asText()), text);
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Ignoring unreadable realtime event: {}", e.toString());
        }
    }
}
