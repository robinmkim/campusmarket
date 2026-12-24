package com.example.campusmarket.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.campusmarket.support.ApiTest;
import com.example.campusmarket.support.Infra;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Forges tokens in the usual ways. Every forgery is one change away from a token that works. */
class JwtSecurityTest extends ApiTest {
    private Person person;

    @BeforeEach
    void signUp() {
        person = newPerson();
    }

    private JWTClaimsSet.Builder validClaims() {
        return new JWTClaimsSet.Builder().subject(person.id()).issuer("campusmarket-api").audience("campusmarket-web")
                .issueTime(new Date()).expirationTime(Date.from(Instant.now().plusSeconds(600)));
    }

    private static String sign(JWTClaimsSet claims, String secret, JWSAlgorithm alg) throws JOSEException {
        SignedJWT jwt = new SignedJWT(new JWSHeader(alg), claims);
        jwt.sign(new MACSigner(secret.getBytes()));
        return jwt.serialize();
    }

    private void assertAccepted(String token) {
        call("GET", "/api/v1/me", token, null).expect(200);
    }

    private void assertRejected(String token) {
        assertThat(call("GET", "/api/v1/me", token, null).expect(401).code()).isEqualTo("unauthenticated");
    }

    @Test
    void controlAHandMadeValidTokenWorks() throws Exception {
        assertAccepted(sign(validClaims().build(), Infra.JWT_SECRET, JWSAlgorithm.HS256));
    }

    @Test
    void wrongKey() throws Exception {
        assertRejected(sign(validClaims().build(), "x".repeat(64), JWSAlgorithm.HS256));
    }

    @Test
    void unsignedTokenWithAlgNone() {
        assertRejected(new PlainJWT(validClaims().build()).serialize());
    }

    @Test
    void rightKeyButUnexpectedAlgorithm() throws Exception {
        assertRejected(sign(validClaims().build(), Infra.JWT_SECRET, JWSAlgorithm.HS512));
    }

    @Test
    void subjectSwappedAfterSigning() {
        Person other = newPerson();
        String[] parts = person.token().split("\\.");
        String claims = new String(Base64.getUrlDecoder().decode(parts[1])).replace(person.id(), other.id());
        parts[1] = Base64.getUrlEncoder().withoutPadding().encodeToString(claims.getBytes());
        assertRejected(String.join(".", parts));
    }

    @Test
    void expired() throws Exception {
        assertRejected(sign(validClaims().expirationTime(Date.from(Instant.now().minusSeconds(30))).build(),
                Infra.JWT_SECRET, JWSAlgorithm.HS256));
    }

    @Test
    void neverExpiring() throws Exception {
        assertRejected(sign(validClaims().expirationTime(null).build(), Infra.JWT_SECRET, JWSAlgorithm.HS256));
    }

    @Test
    void wrongIssuerOrAudience() throws Exception {
        assertRejected(sign(validClaims().issuer("someone-else").build(), Infra.JWT_SECRET, JWSAlgorithm.HS256));
        assertRejected(sign(validClaims().audience("another-app").build(), Infra.JWT_SECRET, JWSAlgorithm.HS256));
    }

    @Test
    void aBadTokenIsRejectedEvenOnPublicPages() {
        call("GET", "/api/v1/listings", "garbage", null).expect(401);
        call("GET", "/api/v1/listings", null, null).expect(200);
    }

    @Test
    void tokenCarriesNoPersonalData() {
        String claims = new String(Base64.getUrlDecoder().decode(person.token().split("\\.")[1]));
        assertThat(claims).doesNotContain(person.email()).doesNotContain("Test Person");
    }
}
