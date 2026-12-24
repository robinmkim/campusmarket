package com.example.campusmarket.listing;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.campusmarket.support.ApiTest;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManagerFactory;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

class ListingApiTest extends ApiTest {
    private static final String LISTINGS = "/api/v1/listings";

    @Autowired
    EntityManagerFactory emf;

    /** A word that appears in no other test's data, so searches see only their own listings. */
    private static String marker() {
        return "m" + UUID.randomUUID().toString().substring(0, 12).replace("-", "");
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private List<String> titles(String query) {
        List<String> out = new ArrayList<>();
        for (JsonNode n : get(LISTINGS + "?" + query, null).expect(200).body().path("items")) {
            out.add(n.path("title").asText());
        }
        return out;
    }

    @Test
    void createReadEditDelete() {
        Person seller = newPerson();
        Res created = post(LISTINGS, seller, listingBody("  Desk  ", "furniture", 4500)).expect(201);
        String url = created.raw().headers().firstValue("Location").orElseThrow();
        assertThat(created.text("title")).isEqualTo("Desk");
        assertThat(created.text("status")).isEqualTo("ACTIVE");
        assertThat(created.body().path("mine").asBoolean()).isTrue();

        assertThat(get(url, null).expect(200).body().path("mine").asBoolean()).isFalse();

        Res edited = call("PUT", url, seller.token(), listingBody("Better desk", "kitchen", 4000)).expect(200);
        assertThat(edited.text("title")).isEqualTo("Better desk");
        assertThat(edited.body().at("/category/slug").asText()).isEqualTo("kitchen");

        call("DELETE", url, seller.token(), null).expect(204);
        call("DELETE", url, seller.token(), null).expect(204); // repeating is harmless
        get(url, null).expect(404);
        get(url, newPerson()).expect(404);
        assertThat(get(url, seller).expect(200).text("status")).isEqualTo("REMOVED");
        assertThat(get("/api/v1/me/listings", seller).body().path("items")).isEmpty();
    }

    @Test
    void onlyTheSellerMayChangeAListing() {
        String id = newListing(newPerson());
        Person other = newPerson();
        call("PUT", LISTINGS + "/" + id, other.token(), listingBody("Mine now", "bikes", 1)).expect(403);
        call("DELETE", LISTINGS + "/" + id, other.token(), null).expect(403);
        call("PATCH", LISTINGS + "/" + id + "/status", other.token(), Map.of("status", "SOLD")).expect(403);
        assertThat(get(LISTINGS + "/" + id, null).text("title")).isEqualTo("Lamp");
    }

    @Test
    void clientsCannotSetSellerOrStatusThroughTheBody() {
        for (String field : List.of("sellerId", "status", "id")) {
            Map<String, Object> body = new HashMap<>(listingBody("X", "bikes", 100));
            body.put(field, "SOLD");
            assertThat(post(LISTINGS, newPerson(), body).expect(400).code()).isEqualTo("malformed_body");
        }
    }

    @ParameterizedTest
    @CsvSource({"title,''", "title,'   '", "description,''", "priceCents,-1", "priceCents,1000001", "priceCents,",
        "condition,", "category,''"})
    void invalidFieldsAreNamed(String field, String value) {
        Map<String, Object> body = new HashMap<>(listingBody("X", "bikes", 100));
        body.put(field, value);
        Res r = post(LISTINGS, newPerson(), body).expect(400);
        assertThat(r.body().path("errors").has(field)).as("%s", r.body()).isTrue();
    }

    @Test
    void otherBadBodies() {
        Person p = newPerson();
        Map<String, Object> body = new HashMap<>(listingBody("X".repeat(101), "bikes", 100));
        assertThat(post(LISTINGS, p, body).expect(400).body().path("errors").has("title")).isTrue();
        assertThat(post(LISTINGS, p, listingBody("X", "spaceships", 1)).expect(400).code()).isEqualTo("unknown_category");
        assertThat(post(LISTINGS, p, listingBody("nul \u0000 byte", "bikes", 1)).expect(400).code())
                .isEqualTo("malformed_body");
        body.put("title", "X");
        body.put("condition", "MINT");
        assertThat(post(LISTINGS, p, body).expect(400).code()).isEqualTo("malformed_body");
    }

    @Test
    void sellerEmailIsNeverPublic() {
        Person seller = newPerson();
        String id = newListing(seller);
        assertThat(get(LISTINGS + "/" + id, null).raw().body()).contains("Test Person").doesNotContain(seller.email());
    }

    @Test
    void searchMatchesEveryWordInTitleOrDescriptionIgnoringCase() {
        String m = marker();
        Person s = newPerson();
        newListing(s, "Blue Lamp " + m, "furniture", 100);
        newListing(s, "Blue Chair " + m, "furniture", 100);
        assertThat(titles("q=" + enc("LAMP " + m))).containsExactly("Blue Lamp " + m);
        assertThat(titles("q=" + enc("blue " + m))).hasSize(2);
        assertThat(titles("q=" + enc("thing " + m))).hasSize(2); // "thing" is only in the description
        assertThat(titles("q=" + enc("sofa " + m))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"' OR '1'='1", "'; DROP TABLE listings; --", "%", "_", "\\", "%' ESCAPE '", "\u0000"})
    void hostileSearchTextIsJustText(String q) {
        String m = marker();
        newListing(newPerson(), "Plain " + m, "bikes", 100);
        List<String> found = titles("q=" + enc(q + " " + m));
        // NUL is dropped, leaving only the marker. Everything else must match literally, and so matches nothing.
        assertThat(found).hasSize(q.equals("\u0000") ? 1 : 0);
        assertThat(jdbc.queryForObject("select count(*) from listings", Long.class)).isPositive();
    }

    @Test
    void percentSignCanBeSearchedFor() {
        String m = marker();
        Person s = newPerson();
        newListing(s, "100% wool " + m, "clothing", 100);
        newListing(s, "1000 wool " + m, "clothing", 100);
        assertThat(titles("q=" + enc("100% " + m))).containsExactly("100% wool " + m);
    }

    @Test
    void filtersAndSortsCombine() {
        String m = marker();
        Person s = newPerson();
        newListing(s, "a " + m, "bikes", 300);
        newListing(s, "b " + m, "bikes", 100);
        newListing(s, "c " + m, "kitchen", 200);
        assertThat(titles("sort=PRICE_ASC&q=" + m)).containsExactly("b " + m, "c " + m, "a " + m);
        assertThat(titles("sort=PRICE_DESC&q=" + m)).containsExactly("a " + m, "c " + m, "b " + m);
        assertThat(titles("q=" + m)).containsExactly("c " + m, "b " + m, "a " + m); // newest first
        assertThat(titles("category=bikes&sort=PRICE_ASC&q=" + m)).containsExactly("b " + m, "a " + m);
        assertThat(titles("minPriceCents=150&maxPriceCents=250&q=" + m)).containsExactly("c " + m);
        assertThat(titles("condition=NEW&q=" + m)).isEmpty();
    }

    @Test
    void pagesDoNotOverlapEvenWhenEveryPriceIsEqual() {
        String m = marker();
        Person s = newPerson();
        for (int i = 0; i < 7; i++) {
            newListing(s, i + " " + m, "bikes", 500);
        }
        List<String> all = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            all.addAll(titles("sort=PRICE_ASC&size=3&page=" + page + "&q=" + m));
        }
        assertThat(all).hasSize(7).doesNotHaveDuplicates();
        JsonNode first = get(LISTINGS + "?size=3&q=" + m, null).body();
        assertThat(first.path("totalItems").asInt()).isEqualTo(7);
        assertThat(first.path("totalPages").asInt()).isEqualTo(3);
    }

    @ParameterizedTest
    @CsvSource({"size=51,size", "size=0,size", "page=-1,page", "page=1001,page", "size=abc,size", "sort=CHEAPEST,sort",
        "minPriceCents=-5,minPriceCents", "minPriceCents=5&maxPriceCents=1,priceRangeOrdered"})
    void badSearchParametersAreNamed(String query, String field) {
        Res r = get(LISTINGS + "?" + query, null).expect(400);
        assertThat(r.body().path("errors").has(field)).as("%s", r.body()).isTrue();
        assertThat(r.raw().body()).doesNotContain("java.");
    }

    @Test
    void otherBadRequests() {
        get(LISTINGS + "/not-a-uuid", null).expect(400);
        get(LISTINGS + "/" + UUID.randomUUID(), null).expect(404);
        assertThat(get("/api/v1/me/listings?size=500", newPerson()).expect(400).code()).isEqualTo("validation_failed");
    }

    @Test
    void searchRunsTheSameNumberOfQueriesForAnyPageSize() {
        String m = marker();
        for (int i = 0; i < 6; i++) {
            newListing(newPerson(), i + " " + m, "bikes", 500); // different sellers, so N+1 would show
        }
        Person viewer = newPerson();
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        try {
            stats.clear();
            get(LISTINGS + "?size=2&q=" + m, viewer).expect(200);
            long small = stats.getPrepareStatementCount();
            stats.clear();
            get(LISTINGS + "?size=5&q=" + m, viewer).expect(200);
            // Page of rows, total count, and the viewer's favorites.
            assertThat(stats.getPrepareStatementCount()).isEqualTo(small).isEqualTo(3);
        } finally {
            stats.setStatisticsEnabled(false);
        }
    }

    @Test
    void favoritesAreIdempotentPrivateAndSurviveRemoval() {
        Person fan = newPerson();
        Person seller = newPerson();
        String id = newListing(seller);
        String url = LISTINGS + "/" + id + "/favorite";
        call("PUT", url, fan.token(), null).expect(204);
        call("PUT", url, fan.token(), null).expect(204);
        assertThat(jdbc.queryForObject("select count(*) from favorites where listing_id = ?::uuid", Integer.class, id))
                .isEqualTo(1);
        assertThat(get(LISTINGS + "/" + id, fan).body().path("favorite").asBoolean()).isTrue();
        assertThat(get(LISTINGS + "/" + id, seller).body().path("favorite").asBoolean()).isFalse();
        assertThat(get("/api/v1/me/favorites", fan).body().path("items")).hasSize(1);
        assertThat(get("/api/v1/me/favorites", seller).body().path("items")).isEmpty();

        call("DELETE", url, fan.token(), null).expect(204);
        call("DELETE", url, fan.token(), null).expect(204);
        assertThat(get("/api/v1/me/favorites", fan).body().path("items")).isEmpty();

        call("PUT", url, fan.token(), null).expect(204);
        call("DELETE", LISTINGS + "/" + id, seller.token(), null).expect(204);
        assertThat(get("/api/v1/me/favorites", fan).body().path("items")).isEmpty();
        call("PUT", url, fan.token(), null).expect(404);
        call("PUT", LISTINGS + "/" + UUID.randomUUID() + "/favorite", fan.token(), null).expect(404);
    }

    @Test
    void simultaneousFavoritesAllSucceed() throws Exception {
        Person fan = newPerson();
        String id = newListing(newPerson());
        List<java.util.concurrent.Callable<Res>> calls = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            calls.add(() -> call("PUT", LISTINGS + "/" + id + "/favorite", fan.token(), null));
        }
        assertThat(atOnce(calls)).allMatch(r -> r.status() == 204);
    }

    @Test
    void categoriesAndHealthAndDocsArePublic() {
        assertThat(get("/api/v1/categories", null).expect(200).body()).hasSize(6);
        assertThat(get("/actuator/health/readiness", null).expect(200).text("status")).isEqualTo("UP");
        JsonNode openapi = get("/openapi", null).expect(200).body();
        assertThat(openapi.path("paths").has("/api/v1/offers/{id}/accept")).isTrue();
        get("/actuator/env", newPerson()).expect(404);
    }
}
