package com.example.campusmarket.favorite;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "favorites")
public class Favorite {
    @EmbeddedId
    private Key id;
    private Instant createdAt;

    protected Favorite() {}

    @Embeddable
    public record Key(UUID userId, UUID listingId) implements Serializable {}
}
