package com.example.campusmarket.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.campusmarket.support.ApiTest;
import com.example.campusmarket.support.Infra;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class RealtimeApiTest extends ApiTest {
    @Autowired
    SessionRegistry sessions;
    @Autowired
    ApplicationEventPublisher events;
    @Autowired
    PlatformTransactionManager transactions;
    @Autowired
    StringRedisTemplate redis;

    private Person seller;
    private Person buyer;
    private String listing;
    private String conversation;

    static final class Client implements WebSocket.Listener {
        final BlockingQueue<String> frames = new LinkedBlockingQueue<>();
        final CompletableFuture<Integer> closed = new CompletableFuture<>();
        private final StringBuilder partial = new StringBuilder();
        WebSocket socket;

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                frames.add(partial.toString());
                partial.setLength(0);
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
            closed.complete(status);
            return null;
        }

        JsonNode next() throws Exception {
            String frame = frames.poll(5, TimeUnit.SECONDS);
            assertThat(frame).as("a frame within 5 seconds").isNotNull();
            return JSON.readTree(frame);
        }

        void assertSilent() throws InterruptedException {
            assertThat(frames.poll(700, TimeUnit.MILLISECONDS)).isNull();
        }
    }

    @BeforeEach
    void people() {
        seller = newPerson();
        buyer = newPerson();
        listing = newListing(seller);
        conversation = newConversation(buyer, listing);
    }

    private String ticket(int onPort, Person p) {
        return callOn(onPort, "POST", "/api/v1/ws-tickets", p.token(), null).expect(201).text("ticket");
    }

    private Client open(int onPort, String ticket, String origin) {
        Client client = new Client();
        client.socket = HTTP.newWebSocketBuilder().header("Origin", origin).connectTimeout(Duration.ofSeconds(5))
                .buildAsync(URI.create("ws://localhost:" + onPort + "/ws?ticket=" + ticket), client).join();
        return client;
    }

    /** Connects and waits for "ready", as real clients must before relying on live events. */
    private Client connect(int onPort, Person p) throws Exception {
        Client client = open(onPort, ticket(onPort, p), Infra.ORIGIN);
        assertThat(client.next().path("type").asText()).isEqualTo("ready");
        return client;
    }

    private void assertRefused(int status, String ticket, String origin) {
        assertThatThrownBy(() -> open(port, ticket, origin)).isInstanceOf(CompletionException.class)
                .cause().isInstanceOfSatisfying(WebSocketHandshakeException.class,
                        e -> assertThat(e.getResponse().statusCode()).isEqualTo(status));
    }

    private void send(int onPort, Person from, String body) {
        callOn(onPort, "POST", "/api/v1/conversations/" + conversation + "/messages", from.token(),
                Map.of("body", body)).expect(201);
    }

    @Test
    void bothParticipantsGetTheMessageAndNobodyElseDoes() throws Exception {
        Client s = connect(port, seller);
        Client b = connect(port, buyer);
        Client outsider = connect(port, newPerson());
        send(port, buyer, "Still available?");
        JsonNode frame = s.next();
        assertThat(frame.path("type").asText()).isEqualTo("message.created");
        assertThat(frame.at("/data/body").asText()).isEqualTo("Still available?");
        assertThat(frame.at("/data/conversationId").asText()).isEqualTo(conversation);
        assertThat(frame.has("recipients")).isFalse();
        assertThat(b.next()).isEqualTo(frame);
        outsider.assertSilent();
    }

    /** Found by the load test: "open" used to be the only signal, and messages sent right after it could vanish. */
    @RepeatedTest(20)
    void nothingSentAfterReadyIsLost() throws Exception {
        Client s = connect(port, seller);
        send(port, buyer, "straight away");
        assertThat(s.next().at("/data/body").asText()).isEqualTo("straight away");
    }

    @Test
    void messagesCrossBetweenTwoInstancesThroughRedis() throws Exception {
        try (ConfigurableApplicationContext second = Infra.startAnotherInstance()) {
            int port2 = ((ServletWebServerApplicationContext) second).getWebServer().getPort();
            assertThat(port2).isNotEqualTo(port);
            Client onFirst = connect(port, buyer);
            Client onSecond = connect(port2, seller);
            // The seller is connected only to the second instance, so local delivery cannot explain what follows.
            assertThat(sessions.connectedUsers()).doesNotContain(UUID.fromString(seller.id()));

            send(port, buyer, "from the first");
            assertThat(onSecond.next().at("/data/body").asText()).isEqualTo("from the first");
            assertThat(onFirst.next().at("/data/body").asText()).isEqualTo("from the first");

            send(port2, seller, "from the second");
            assertThat(onFirst.next().at("/data/body").asText()).isEqualTo("from the second");
        }
    }

    @Test
    void offerChangesArePushedToBothSides() throws Exception {
        Client s = connect(port, seller);
        String offer = newOffer(buyer, listing, 900);
        JsonNode made = s.next();
        assertThat(made.path("type").asText()).isEqualTo("offer.changed");
        assertThat(made.at("/data/offerId").asText()).isEqualTo(offer);
        Client b = connect(port, buyer);
        post("/api/v1/offers/" + offer + "/accept", seller, null).expect(200);
        assertThat(b.next().at("/data/status").asText()).isEqualTo("ACCEPTED");
    }

    @Test
    void aTicketWorksOnce() {
        String ticket = ticket(port, buyer);
        open(port, ticket, Infra.ORIGIN);
        assertRefused(401, ticket, Infra.ORIGIN);
    }

    @Test
    void badTicketsAndForeignOriginsAreRefused() {
        assertRefused(401, "", Infra.ORIGIN);
        assertRefused(401, "made-up", Infra.ORIGIN);
        assertRefused(401, buyer.token().substring(0, 60), Infra.ORIGIN);
        assertRefused(401, "x".repeat(500), Infra.ORIGIN);
        String good = ticket(port, buyer);
        assertRefused(403, good, "http://evil.test");
        open(port, good, Infra.ORIGIN); // a refused origin did not use the ticket up
    }

    @Test
    void ticketsExpire() {
        String ticket = ticket(port, buyer);
        assertThat(redis.getExpire("ws:ticket:" + ticket)).isBetween(1L, 30L);
    }

    @Test
    void theSocketIsReceiveOnly() throws Exception {
        Client c = connect(port, buyer);
        c.socket.sendText("{\"hello\":1}", true).join();
        assertThat(c.closed.get(5, TimeUnit.SECONDS)).isEqualTo(1003);
    }

    @Test
    void nothingIsAnnouncedWhenTheTransactionRollsBack() throws Exception {
        Client b = connect(port, buyer);
        RealtimeEvent event = new RealtimeEvent(Set.of(UUID.fromString(buyer.id())), "test", Map.of("n", 1));
        TransactionTemplate tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(status -> {
            events.publishEvent(event);
            status.setRollbackOnly();
        });
        b.assertSilent();
        tx.executeWithoutResult(status -> events.publishEvent(event));
        assertThat(b.next().path("type").asText()).isEqualTo("test");
    }

    @Test
    void anUnreadableEventDoesNotStopLaterOnes() throws Exception {
        Client b = connect(port, buyer);
        redis.convertAndSend(RealtimePublisher.CHANNEL, "not json");
        redis.convertAndSend(RealtimePublisher.CHANNEL, "{}");
        send(port, seller, "still here");
        assertThat(b.next().at("/data/body").asText()).isEqualTo("still here");
    }

    @Test
    void closingRemovesTheSession() throws Exception {
        Client b = connect(port, buyer);
        UUID id = UUID.fromString(buyer.id());
        assertThat(sessions.connectedUsers()).contains(id);
        b.socket.sendClose(WebSocket.NORMAL_CLOSURE, "").join();
        for (int i = 0; i < 50 && sessions.connectedUsers().contains(id); i++) {
            Thread.sleep(50);
        }
        assertThat(sessions.connectedUsers()).doesNotContain(id);
    }
}
