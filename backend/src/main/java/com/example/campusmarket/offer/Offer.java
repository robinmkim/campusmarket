package com.example.campusmarket.offer;

import com.example.campusmarket.auth.User;
import com.example.campusmarket.listing.Listing;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "offers")
public class Offer {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id")
    private Listing listing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "buyer_id")
    private User buyer;

    private int amountCents;

    @Enumerated(EnumType.STRING)
    private OfferStatus status;

    private Instant createdAt;
    private Instant decidedAt;

    protected Offer() {}

    Offer(Listing listing, User buyer, int amountCents, Instant now) {
        this.id = UUID.randomUUID();
        this.listing = listing;
        this.buyer = buyer;
        this.amountCents = amountCents;
        this.status = OfferStatus.PENDING;
        this.createdAt = now;
    }

    void decide(OfferStatus next, Instant now) {
        this.status = next;
        this.decidedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public Listing getListing() {
        return listing;
    }

    public User getBuyer() {
        return buyer;
    }

    public int getAmountCents() {
        return amountCents;
    }

    public OfferStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
