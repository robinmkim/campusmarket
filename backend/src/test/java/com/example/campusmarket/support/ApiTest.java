package com.example.campusmarket.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Runs the whole application on a real port and talks to it over HTTP, filters and transactions included. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class ApiTest {
    protected static final ObjectMapper JSON = new ObjectMapper();
    protected static final HttpClient HTTP = HttpClient.newHttpClient();
    protected static final String PASSWORD = "correct-horse-battery";

    @LocalServerPort
    protected int port;

    @Autowired
    protected JdbcTemplate jdbc;

    @DynamicPropertySource
    static void infra(DynamicPropertyRegistry registry) {
        Infra.properties().forEach((k, v) -> registry.add(k, () -> v));
    }

    public record Res(int status, JsonNode body, HttpResponse<String> raw) {
        public String code() {
            return body.path("code").asText();
        }

        public Res expect(int expected) {
            assertThat(status).as("response: %s", body).isEqualTo(expected);
            return this;
        }

        public String text(String field) {
            return body.path(field).asText();
        }
    }

    public record Person(String id, String email, String token) {}

    protected Res call(String method, String path, String token, Object body) {
        return callOn(port, method, path, token, body);
    }

    protected Res callOn(int onPort, String method, String path, String token, Object body) {
        try {
            HttpRequest.Builder req = HttpRequest.newBuilder(URI.create("http://localhost:" + onPort + path));
            if (token != null) {
                req.header("Authorization", "Bearer " + token);
            }
            if (body == null) {
                req.method(method, HttpRequest.BodyPublishers.noBody());
            } else {
                String text = body instanceof String s ? s : JSON.writeValueAsString(body);
                req.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(text));
            }
            HttpResponse<String> res = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
            return new Res(res.statusCode(), JSON.readTree(res.body().isEmpty() ? "{}" : res.body()), res);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    protected Res get(String path, Person as) {
        return call("GET", path, as == null ? null : as.token(), null);
    }

    protected Res post(String path, Person as, Object body) {
        return call("POST", path, as == null ? null : as.token(), body);
    }

    protected static String uniqueEmail() {
        return "t" + UUID.randomUUID().toString().replace("-", "") + "@campus.example";
    }

    protected Person newPerson() {
        String email = uniqueEmail();
        Res r = call("POST", "/api/v1/auth/signup", null,
                Map.of("email", email, "displayName", "Test Person", "password", PASSWORD)).expect(201);
        return new Person(r.body().at("/user/id").asText(), email, r.text("accessToken"));
    }

    protected static Map<String, Object> listingBody(String title, String category, int priceCents) {
        return Map.of("title", title, "description", "A thing for sale", "category", category, "condition", "GOOD",
                "priceCents", priceCents);
    }

    protected String newListing(Person seller) {
        return newListing(seller, "Lamp", "furniture", 2000);
    }

    protected String newListing(Person seller, String title, String category, int priceCents) {
        return post("/api/v1/listings", seller, listingBody(title, category, priceCents)).expect(201).text("id");
    }

    protected String newOffer(Person buyer, String listingId, int cents) {
        return post("/api/v1/listings/" + listingId + "/offers", buyer, Map.of("amountCents", cents)).expect(201)
                .text("id");
    }

    protected String newConversation(Person buyer, String listingId) {
        return post("/api/v1/listings/" + listingId + "/conversation", buyer, null).expect(201).text("id");
    }

    /** Releases all calls at the same instant and returns their results in order. */
    protected static <T> List<T> atOnce(List<Callable<T>> calls) throws Exception {
        CountDownLatch ready = new CountDownLatch(calls.size());
        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(calls.size())) {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> call : calls) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return call.call();
                }));
            }
            ready.await();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get());
            }
            return results;
        }
    }
}
