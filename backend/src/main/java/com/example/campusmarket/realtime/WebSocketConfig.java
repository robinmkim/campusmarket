package com.example.campusmarket.realtime;

import com.example.campusmarket.auth.CurrentUser;
import com.example.campusmarket.config.AppProperties;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.socket.server.support.OriginHandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

@Configuration
@EnableWebSocket
class WebSocketConfig implements WebSocketConfigurer {
    private static final String USER = "user";

    private final TicketService tickets;
    private final SessionRegistry sessions;
    private final AppProperties props;

    WebSocketConfig(TicketService tickets, SessionRegistry sessions, AppProperties props) {
        this.tickets = tickets;
        this.sessions = sessions;
        this.props = props;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        List<String> origins = props.realtime().allowedOrigins();
        registry.addHandler(new Handler(), "/ws")
                // CORS does not apply to WebSockets, so the server has to check Origin itself. Spring appends its own
                // origin check after custom interceptors; it is listed first here so that a refused origin does not
                // use up the ticket.
                .setAllowedOrigins(origins.toArray(String[]::new))
                .addInterceptors(new OriginHandshakeInterceptor(origins), new TicketInterceptor());
    }

    @Bean
    RedisMessageListenerContainer realtimeListener(RedisConnectionFactory redis, RealtimeSubscriber subscriber) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(redis);
        container.addMessageListener(subscriber, new ChannelTopic(RealtimePublisher.CHANNEL));
        return container;
    }

    private final class TicketInterceptor implements HandshakeInterceptor {
        @Override
        public boolean beforeHandshake(ServerHttpRequest req, ServerHttpResponse res, WebSocketHandler handler,
                Map<String, Object> attributes) {
            String ticket = UriComponentsBuilder.fromUri(req.getURI()).build().getQueryParams().getFirst("ticket");
            Optional<CurrentUser> user = tickets.redeem(ticket);
            if (user.isEmpty()) {
                res.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            attributes.put(USER, user.get());
            return true;
        }

        @Override
        public void afterHandshake(ServerHttpRequest req, ServerHttpResponse res, WebSocketHandler handler,
                Exception e) {}
    }

    /** Server-to-client only. Messages are sent over REST, which already has validation, auth and error responses. */
    private final class Handler extends TextWebSocketHandler {
        @Override
        public void afterConnectionEstablished(WebSocketSession session) {
            session.setTextMessageSizeLimit(1024);
            CurrentUser user = user(session);
            sessions.add(user.id(), session, user.tokenExpiresAt());
            // The browser's onopen fires when the handshake ends, slightly before the line above runs, and a message
            // sent in between would reach nobody. Clients wait for this frame before they fetch what they missed.
            sessions.send(user.id(), session.getId(), "{\"type\":\"ready\"}");
        }

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason("send messages over the REST API"));
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
            sessions.remove(user(session).id(), session.getId());
        }

        private static CurrentUser user(WebSocketSession session) {
            return (CurrentUser) session.getAttributes().get(USER);
        }
    }
}
