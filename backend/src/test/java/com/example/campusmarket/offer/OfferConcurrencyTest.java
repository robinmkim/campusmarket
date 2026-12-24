package com.example.campusmarket.offer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.campusmarket.support.ApiTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

class OfferConcurrencyTest extends ApiTest {
    private int countOffers(String listing, String status) {
        return jdbc.queryForObject("select count(*) from offers where listing_id = ?::uuid and status = ?",
                Integer.class, listing, status);
    }

    private String status(String table, String id) {
        return jdbc.queryForObject("select status from " + table + " where id = ?::uuid", String.class, id);
    }

    @RepeatedTest(5)
    void acceptingEveryOfferAtOnceLeavesExactlyOneWinner() throws Exception {
        int n = 20;
        Person seller = newPerson();
        String listing = newListing(seller);
        List<Callable<Res>> accepts = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String offer = newOffer(newPerson(), listing, 1000 + i);
            accepts.add(() -> post("/api/v1/offers/" + offer + "/accept", seller, null));
        }
        List<Res> results = atOnce(accepts);

        assertThat(results.stream().filter(r -> r.status() == 200)).hasSize(1);
        assertThat(results.stream().filter(r -> r.status() == 409)).hasSize(n - 1);
        assertThat(countOffers(listing, "ACCEPTED")).isEqualTo(1);
        assertThat(countOffers(listing, "REJECTED")).isEqualTo(n - 1);
        assertThat(status("listings", listing)).isEqualTo("RESERVED");
    }

    /** Whoever gets the lock first wins; the state must agree with the winner either way. */
    @RepeatedTest(15)
    void acceptRacingWithdrawIsConsistent() throws Exception {
        Person seller = newPerson();
        Person buyer = newPerson();
        String listing = newListing(seller);
        String offer = newOffer(buyer, listing, 1000);
        List<Res> r = atOnce(List.of(
                () -> post("/api/v1/offers/" + offer + "/accept", seller, null),
                () -> post("/api/v1/offers/" + offer + "/withdraw", buyer, null)));
        boolean accepted = r.get(0).status() == 200;
        assertThat(r.get(1).status()).isEqualTo(accepted ? 409 : 200);
        assertThat(status("offers", offer)).isEqualTo(accepted ? "ACCEPTED" : "WITHDRAWN");
        assertThat(status("listings", listing)).isEqualTo(accepted ? "RESERVED" : "ACTIVE");
    }

    @RepeatedTest(10)
    void noOfferStaysPendingOnAReservedItem() throws Exception {
        Person seller = newPerson();
        String listing = newListing(seller);
        String offer = newOffer(newPerson(), listing, 1000);
        Person late = newPerson();
        atOnce(List.of(
                () -> post("/api/v1/offers/" + offer + "/accept", seller, null).expect(200),
                () -> post("/api/v1/listings/" + listing + "/offers", late, Map.of("amountCents", 5))));
        assertThat(countOffers(listing, "PENDING")).isZero();
    }

    @Test
    void doubleClickingOfferCreatesOneOffer() throws Exception {
        String listing = newListing(newPerson());
        Person buyer = newPerson();
        List<Callable<Res>> calls = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            calls.add(() -> post("/api/v1/listings/" + listing + "/offers", buyer, Map.of("amountCents", 700)));
        }
        assertThat(atOnce(calls).stream().filter(r -> r.status() == 201)).hasSize(1);
        assertThat(countOffers(listing, "PENDING")).isEqualTo(1);
    }

    /** Skips the service, and with it the lock, to show that the index alone still refuses a second winner. */
    @Test
    void theDatabaseItselfRefusesASecondAcceptedOffer() {
        String listing = newListing(newPerson());
        String a = newOffer(newPerson(), listing, 1);
        String b = newOffer(newPerson(), listing, 2);
        String accept = "update offers set status = 'ACCEPTED' where id = ?::uuid";
        jdbc.update(accept, a);
        assertThatThrownBy(() -> jdbc.update(accept, b)).isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("offers_one_accepted_per_listing");
    }
}
