package com.example.campusmarket.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.campusmarket.support.ApiTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConversationApiTest extends ApiTest {
    private Person seller;
    private Person buyer;
    private String listing;

    @BeforeEach
    void people() {
        seller = newPerson();
        buyer = newPerson();
        listing = newListing(seller);
    }

    private Res send(Person from, String conversation, String body) {
        return post("/api/v1/conversations/" + conversation + "/messages", from, Map.of("body", body));
    }

    private List<String> bodies(JsonNode page) {
        List<String> out = new ArrayList<>();
        page.path("items").forEach(m -> out.add(m.path("body").asText()));
        return out;
    }

    @Test
    void buyerAndSellerTalk() {
        String c = newConversation(buyer, listing);
        assertThat(get("/api/v1/conversations", seller).body().path("items")).as("empty chats stay hidden from sellers")
                .isEmpty();
        send(buyer, c, " Is this available? ").expect(201);
        send(seller, c, "Yes").expect(201);

        assertThat(bodies(get("/api/v1/conversations/" + c + "/messages", seller).expect(200).body()))
                .containsExactly("Is this available?", "Yes");
        JsonNode forSeller = get("/api/v1/conversations", seller).body().path("items").get(0);
        assertThat(forSeller.at("/lastMessage/body").asText()).isEqualTo("Yes");
        assertThat(forSeller.at("/otherPerson/id").asText()).isEqualTo(buyer.id());
        assertThat(forSeller.path("iAmSeller").asBoolean()).isTrue();
        assertThat(get("/api/v1/conversations/" + c, buyer).body().at("/otherPerson/id").asText())
                .isEqualTo(seller.id());
    }

    @Test
    void oneConversationPerBuyerAndListingEvenWhenOpenedAtOnce() throws Exception {
        List<Callable<Res>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            calls.add(() -> post("/api/v1/listings/" + listing + "/conversation", buyer, null));
        }
        List<Res> results = atOnce(calls);
        assertThat(results.stream().map(r -> r.text("id")).distinct()).hasSize(1);
        assertThat(results.stream().filter(r -> r.status() == 201)).hasSize(1);
        assertThat(results.stream().filter(r -> r.status() == 200)).hasSize(7);
    }

    @Test
    void outsidersCannotTellTheConversationExists() {
        String c = newConversation(buyer, listing);
        Person outsider = newPerson();
        get("/api/v1/conversations/" + c, outsider).expect(404);
        get("/api/v1/conversations/" + c + "/messages", outsider).expect(404);
        send(outsider, c, "hi").expect(404);
        assertThat(get("/api/v1/conversations", outsider).body().path("items")).isEmpty();
    }

    @Test
    void rulesForStarting() {
        assertThat(post("/api/v1/listings/" + listing + "/conversation", seller, null).expect(400).code())
                .isEqualTo("own_listing");
        String existing = newConversation(buyer, listing);
        call("DELETE", "/api/v1/listings/" + listing, seller.token(), null).expect(204);
        post("/api/v1/listings/" + listing + "/conversation", newPerson(), null).expect(404);
        // People already talking can still finish their conversation.
        send(buyer, existing, "Did you sell it?").expect(201);
        String sold = newListing(seller);
        call("PATCH", "/api/v1/listings/" + sold + "/status", seller.token(), Map.of("status", "SOLD")).expect(200);
        assertThat(post("/api/v1/listings/" + sold + "/conversation", buyer, null).expect(409).code())
                .isEqualTo("listing_not_active");
    }

    @Test
    void messageValidation() {
        String c = newConversation(buyer, listing);
        send(buyer, c, "   ").expect(400);
        send(buyer, c, "x".repeat(2001)).expect(400);
        String html = "<script>alert(1)</script>";
        assertThat(send(buyer, c, html).expect(201).text("body")).isEqualTo(html); // stored as is, escaped on display
    }

    @Test
    void historyPagesInBothDirections() {
        String c = newConversation(buyer, listing);
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ids.add(send(buyer, c, "m" + i).expect(201).body().path("id").asLong());
        }
        String url = "/api/v1/conversations/" + c + "/messages?limit=2";
        JsonNode latest = get(url, buyer).expect(200).body();
        assertThat(bodies(latest)).containsExactly("m3", "m4");
        assertThat(latest.path("hasMore").asBoolean()).isTrue();
        assertThat(bodies(get(url + "&before=" + ids.get(3), buyer).body())).containsExactly("m1", "m2");
        assertThat(bodies(get(url + "&after=" + ids.get(1), buyer).body())).containsExactly("m2", "m3");
        JsonNode end = get(url + "&after=" + ids.get(3), buyer).body();
        assertThat(bodies(end)).containsExactly("m4");
        assertThat(end.path("hasMore").asBoolean()).isFalse();
        assertThat(get(url + "&after=1&before=2", buyer).expect(400).code()).isEqualTo("bad_cursor");
        get("/api/v1/conversations/" + c + "/messages?limit=101", buyer).expect(400);
    }

    /** While others write, a reader following "after" must see every message: none may appear behind the cursor. */
    @Test
    void aPollingReaderNeverMissesAMessage() throws Exception {
        String c = newConversation(buyer, listing);
        int writers = 8;
        int each = 15;
        List<Callable<List<String>>> tasks = new ArrayList<>();
        for (int w = 0; w < writers; w++) {
            int id = w;
            tasks.add(() -> {
                for (int i = 0; i < each; i++) {
                    send(id % 2 == 0 ? buyer : seller, c, id + "-" + i).expect(201);
                }
                return List.of();
            });
        }
        tasks.add(() -> {
            List<String> seen = new ArrayList<>();
            long after = 0;
            long deadline = System.nanoTime() + 20_000_000_000L;
            while (seen.size() < writers * each && System.nanoTime() < deadline) {
                for (JsonNode m : get("/api/v1/conversations/" + c + "/messages?limit=100&after=" + after, buyer).body()
                        .path("items")) {
                    seen.add(m.path("body").asText());
                    after = m.path("id").asLong();
                }
            }
            return seen;
        });
        assertThat(atOnce(tasks).getLast()).hasSize(writers * each).doesNotHaveDuplicates();
    }
}
