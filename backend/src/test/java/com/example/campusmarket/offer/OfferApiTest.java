package com.example.campusmarket.offer;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.campusmarket.support.ApiTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OfferApiTest extends ApiTest {
    private Person seller;
    private Person buyer;
    private String listing;

    @BeforeEach
    void people() {
        seller = newPerson();
        buyer = newPerson();
        listing = newListing(seller);
    }

    private Res act(Person as, String offer, String action) {
        return post("/api/v1/offers/" + offer + "/" + action, as, null);
    }

    private Res setStatus(String status) {
        return call("PATCH", "/api/v1/listings/" + listing + "/status", seller.token(), Map.of("status", status));
    }

    private String offerStatus(String id) {
        return jdbc.queryForObject("select status from offers where id = ?::uuid", String.class, id);
    }

    private String listingStatus() {
        return get("/api/v1/listings/" + listing, seller).text("status");
    }

    @Test
    void acceptingReservesTheItemAndRejectsEveryoneElse() {
        Person other = newPerson();
        String winner = newOffer(buyer, listing, 1800);
        String loser = newOffer(other, listing, 1500);

        assertThat(act(seller, winner, "accept").expect(200).text("status")).isEqualTo("ACCEPTED");
        assertThat(offerStatus(loser)).isEqualTo("REJECTED");
        assertThat(listingStatus()).isEqualTo("RESERVED");
        assertThat(act(seller, loser, "accept").expect(409).code()).isEqualTo("offer_not_pending");
        assertThat(post("/api/v1/listings/" + listing + "/offers", other, Map.of("amountCents", 9999)).expect(409)
                .code()).isEqualTo("listing_not_active");
    }

    @Test
    void whoMayDoWhat() {
        String offer = newOffer(buyer, listing, 1000);
        act(buyer, offer, "accept").expect(403);
        act(buyer, offer, "reject").expect(403);
        act(seller, offer, "withdraw").expect(403);
        for (String action : new String[] {"accept", "reject", "withdraw"}) {
            act(newPerson(), offer, action).expect(404);
        }
        assertThat(offerStatus(offer)).isEqualTo("PENDING");
    }

    @Test
    void sellersCannotBidOnTheirOwnItem() {
        assertThat(post("/api/v1/listings/" + listing + "/offers", seller, Map.of("amountCents", 1)).expect(400).code())
                .isEqualTo("own_listing");
    }

    @Test
    void amountsAreValidated() {
        for (int bad : new int[] {0, -5, 1_000_001}) {
            Res r = post("/api/v1/listings/" + listing + "/offers", buyer, Map.of("amountCents", bad)).expect(400);
            assertThat(r.body().path("errors").has("amountCents")).isTrue();
        }
        post("/api/v1/listings/" + listing + "/offers", buyer, "{}").expect(400);
    }

    @Test
    void onePendingOfferAtATimeButWithdrawingAllowsANewOne() {
        String first = newOffer(buyer, listing, 1000);
        assertThat(post("/api/v1/listings/" + listing + "/offers", buyer, Map.of("amountCents", 1200)).expect(409)
                .code()).isEqualTo("offer_pending");
        assertThat(act(buyer, first, "withdraw").expect(200).text("status")).isEqualTo("WITHDRAWN");
        act(seller, first, "accept").expect(409);
        newOffer(buyer, listing, 1200);
    }

    @Test
    void sentAndReceivedBoxesShowOnlyYourOwn() {
        newOffer(buyer, listing, 1000);
        JsonNode sent = get("/api/v1/me/offers?box=SENT", buyer).expect(200).body().path("items");
        JsonNode received = get("/api/v1/me/offers?box=RECEIVED", seller).expect(200).body().path("items");
        assertThat(sent).hasSize(1);
        assertThat(received).isEqualTo(sent);
        assertThat(received.toString()).doesNotContain("@campus.example");
        assertThat(get("/api/v1/me/offers?box=RECEIVED", buyer).body().path("items")).isEmpty();
        assertThat(get("/api/v1/me/offers?box=SENT", newPerson()).body().path("items")).isEmpty();
        get("/api/v1/me/offers", buyer).expect(400);
    }

    @Test
    void sellingAReservedItemKeepsTheAcceptedOffer() {
        String offer = newOffer(buyer, listing, 1000);
        act(seller, offer, "accept").expect(200);
        assertThat(setStatus("SOLD").expect(200).text("status")).isEqualTo("SOLD");
        assertThat(offerStatus(offer)).isEqualTo("ACCEPTED");
        assertThat(setStatus("ACTIVE").expect(409).code()).isEqualTo("bad_transition");
        assertThat(call("DELETE", "/api/v1/listings/" + listing, seller.token(), null).expect(409).code())
                .isEqualTo("listing_sold");
    }

    @Test
    void relistingCancelsTheAcceptedOfferSoAnotherCanBeAccepted() {
        String offer = newOffer(buyer, listing, 1000);
        act(seller, offer, "accept").expect(200);
        setStatus("ACTIVE").expect(200);
        assertThat(offerStatus(offer)).isEqualTo("REJECTED");
        act(seller, newOffer(buyer, listing, 1100), "accept").expect(200);
    }

    @Test
    void sellingElsewhereOrRemovingRejectsPendingOffers() {
        String a = newOffer(buyer, listing, 1000);
        setStatus("SOLD").expect(200);
        assertThat(offerStatus(a)).isEqualTo("REJECTED");

        listing = newListing(seller);
        String b = newOffer(buyer, listing, 1000);
        call("DELETE", "/api/v1/listings/" + listing, seller.token(), null).expect(204);
        assertThat(offerStatus(b)).isEqualTo("REJECTED");
    }

    @Test
    void sellersCannotSkipTheOfferFlow() {
        assertThat(setStatus("RESERVED").expect(409).code()).isEqualTo("bad_transition");
        assertThat(setStatus("REMOVED").expect(409).code()).isEqualTo("bad_transition");
        assertThat(setStatus("ACTIVE").expect(409).code()).isEqualTo("bad_transition");
    }

    @Test
    void reservedItemsCannotBeEdited() {
        act(seller, newOffer(buyer, listing, 1000), "accept").expect(200);
        assertThat(call("PUT", "/api/v1/listings/" + listing, seller.token(), listingBody("New", "bikes", 1))
                .expect(409).code()).isEqualTo("listing_not_active");
    }
}
