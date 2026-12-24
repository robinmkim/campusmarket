package com.example.campusmarket.conversation;

import com.example.campusmarket.auth.User;
import com.example.campusmarket.listing.Listing;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversations")
public class Conversation {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id")
    private Listing listing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "buyer_id")
    private User buyer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_id")
    private User seller;

    private Instant createdAt;
    private Instant lastMessageAt;

    protected Conversation() {}

    boolean includes(UUID userId) {
        return buyer.getId().equals(userId) || seller.getId().equals(userId);
    }

    User otherThan(UUID userId) {
        return buyer.getId().equals(userId) ? seller : buyer;
    }

    void messageSentAt(Instant when) {
        this.lastMessageAt = when;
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

    public User getSeller() {
        return seller;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastMessageAt() {
        return lastMessageAt;
    }
}
