package com.example.campusmarket.favorite;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface FavoriteRepository extends Repository<Favorite, Favorite.Key> {

    // ON CONFLICT keeps repeated and simultaneous requests harmless without a read-then-write race.
    @Modifying
    @Query(value = "insert into favorites (user_id, listing_id, created_at) values (:userId, :listingId, :now) "
            + "on conflict do nothing", nativeQuery = true)
    int add(UUID userId, UUID listingId, Instant now);

    @Modifying
    @Query("delete from Favorite f where f.id.userId = :userId and f.id.listingId = :listingId")
    int remove(UUID userId, UUID listingId);

    @Query("select f.id.listingId from Favorite f where f.id.userId = :userId and f.id.listingId in :listingIds")
    Set<UUID> favoriteIdsAmong(UUID userId, Collection<UUID> listingIds);
}
