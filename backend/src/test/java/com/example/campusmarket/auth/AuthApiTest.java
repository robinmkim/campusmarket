package com.example.campusmarket.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.campusmarket.support.ApiTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AuthApiTest extends ApiTest {
    private static final String SIGNUP = "/api/v1/auth/signup";
    private static final String LOGIN = "/api/v1/auth/login";

    private static Map<String, String> signup(String email, String name, String password) {
        return Map.of("email", email, "displayName", name, "password", password);
    }

    private static Map<String, String> login(String email, String password) {
        return Map.of("email", email, "password", password);
    }

    @Test
    void signupThenLoginThenMe() {
        String email = uniqueEmail();
        Res created = post(SIGNUP, null, signup(email, "  Rowan  ", PASSWORD)).expect(201);
        assertThat(created.body().at("/user/displayName").asText()).isEqualTo("Rowan");
        assertThat(created.raw().body()).doesNotContain(PASSWORD).doesNotContainIgnoringCase("hash");

        Res in = post(LOGIN, null, login(email.toUpperCase(), PASSWORD)).expect(200);
        Res me = call("GET", "/api/v1/me", in.text("accessToken"), null).expect(200);
        assertThat(me.text("email")).isEqualTo(email);
    }

    @Test
    void passwordIsStoredAsBcrypt() {
        Person p = newPerson();
        String hash = jdbc.queryForObject("select password_hash from users where email = ?", String.class, p.email());
        assertThat(hash).startsWith("$2a$").doesNotContain(PASSWORD);
    }

    @ParameterizedTest
    @ValueSource(strings = {"someone@gmail.example", "a@campus.example.evil.example", "a@notcampus.example",
        "a@sub.campus.example"})
    void onlyTheCampusDomainMaySignUp(String email) {
        assertThat(post(SIGNUP, null, signup(email, "X", PASSWORD)).expect(400).code()).isEqualTo("email_domain");
    }

    @ParameterizedTest
    @CsvSource({"not-an-email,Rowan,long-enough-pw,email", "a@campus.example,'  ',long-enough-pw,displayName",
        "a@campus.example,Rowan,short,password"})
    void badSignupFieldsAreNamed(String email, String name, String password, String field) {
        Res r = post(SIGNUP, null, signup(email, name, password)).expect(400);
        assertThat(r.code()).isEqualTo("validation_failed");
        assertThat(r.body().path("errors").has(field)).isTrue();
    }

    @Test
    void passwordLimitCountsBytesNotCharacters() {
        String password = "é".repeat(40); // 40 characters, 80 bytes; BCrypt reads only 72
        assertThat(post(SIGNUP, null, signup(uniqueEmail(), "R", password)).expect(400).code())
                .isEqualTo("password_too_long");
    }

    @Test
    void sameEmailInDifferentCaseIsADuplicate() {
        Person p = newPerson();
        assertThat(post(SIGNUP, null, signup(p.email().toUpperCase(), "Copy", PASSWORD)).expect(409).code())
                .isEqualTo("email_taken");
    }

    @Test
    void simultaneousSignupsWithOneEmailCreateOneAccount() throws Exception {
        String email = uniqueEmail();
        List<Callable<Res>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            calls.add(() -> post(SIGNUP, null, signup(email, "Racer", PASSWORD)));
        }
        List<Integer> statuses = atOnce(calls).stream().map(Res::status).sorted().toList();
        assertThat(statuses).containsExactly(201, 409, 409, 409, 409, 409, 409, 409);
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() {
        Person p = newPerson();
        Res wrong = post(LOGIN, null, login(p.email(), "wrong-password-1")).expect(401);
        Res unknown = post(LOGIN, null, login(uniqueEmail(), "wrong-password-1")).expect(401);
        assertThat(wrong.body()).isEqualTo(unknown.body());
    }

    @Test
    void repeatedFailuresLockTheAccountEvenForTheRightPassword() {
        Person p = newPerson();
        for (int i = 0; i < 5; i++) { // LOGIN_MAX_FAILURES in Infra
            post(LOGIN, null, login(p.email(), "wrong-password-" + i)).expect(401);
        }
        assertThat(post(LOGIN, null, login(p.email(), PASSWORD)).expect(429).code()).isEqualTo("too_many_attempts");
        post(LOGIN, null, login(newPerson().email(), PASSWORD)).expect(200); // other accounts are unaffected
    }

    @Test
    void aSuccessfulLoginClearsEarlierFailures() {
        Person p = newPerson();
        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < 4; i++) {
                post(LOGIN, null, login(p.email(), "wrong-password-1")).expect(401);
            }
            post(LOGIN, null, login(p.email(), PASSWORD)).expect(200);
        }
    }

    @Test
    void protectedEndpointsRejectAnonymousCallersWithProblemJson() {
        for (String path : List.of("/api/v1/me", "/api/v1/me/listings", "/api/v1/me/favorites",
                "/api/v1/me/offers?box=SENT", "/api/v1/conversations")) {
            Res r = get(path, null).expect(401);
            assertThat(r.code()).isEqualTo("unauthenticated");
            assertThat(r.raw().headers().firstValue("Content-Type").orElseThrow()).contains("application/problem+json");
        }
        post("/api/v1/listings", null, listingBody("X", "bikes", 100)).expect(401);
        post("/api/v1/ws-tickets", null, null).expect(401);
    }

    @Test
    void malformedJsonAndUnknownRoutesUseTheSameErrorShape() {
        assertThat(post(LOGIN, null, "{not json").expect(400).code()).isEqualTo("malformed_body");
        Res missing = get("/api/v1/nope", newPerson()).expect(404);
        assertThat(missing.code()).isEqualTo("not_found");
        assertThat(missing.raw().body()).doesNotContain("Exception");
    }
}
