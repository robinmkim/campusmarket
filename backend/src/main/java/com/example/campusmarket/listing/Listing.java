package com.example.campusmarket.listing;

import com.example.campusmarket.auth.User;
import jakarta.persistence.Column;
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
@Table(name = "listings")
public class Listing {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_id")
    private User seller;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id")
    private Category category;

    private String title;
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_condition")
    private ItemCondition condition;

    private int priceCents;

    @Enumerated(EnumType.STRING)
    private ListingStatus status;

    private Instant createdAt;
    private Instant updatedAt;

    protected Listing() {}

    public Listing(User seller, Category category, String title, String description, ItemCondition condition,
            int priceCents, Instant now) {
        this.id = UUID.randomUUID();
        this.seller = seller;
        this.status = ListingStatus.ACTIVE;
        this.createdAt = now;
        edit(category, title, description, condition, priceCents, now);
    }

    public final void edit(Category category, String title, String description, ItemCondition condition,
            int priceCents, Instant now) {
        this.category = category;
        this.title = title.strip();
        this.description = description.strip();
        this.condition = condition;
        this.priceCents = priceCents;
        this.updatedAt = now;
    }

    public void changeStatus(ListingStatus next, Instant now) {
        this.status = next;
        this.updatedAt = now;
    }

    public boolean isSoldBy(UUID userId) {
        return seller.getId().equals(userId);
    }

    public UUID getId() {
        return id;
    }

    public User getSeller() {
        return seller;
    }

    public Category getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public ItemCondition getCondition() {
        return condition;
    }

    public int getPriceCents() {
        return priceCents;
    }

    public ListingStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
