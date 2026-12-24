package com.example.campusmarket.offer;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface OfferRepository extends JpaRepository<Offer, UUID> {

    /** Reads only the id, so neither the offer nor the listing enters the persistence context before the lock. */
    @Query("select o.listing.id from Offer o where o.id = :offerId")
    Optional<UUID> findListingIdOf(UUID offerId);

    List<Offer> findByListingIdAndStatusIn(UUID listingId, Collection<OfferStatus> statuses);

    boolean existsByListingIdAndBuyerIdAndStatus(UUID listingId, UUID buyerId, OfferStatus status);

    @EntityGraph(attributePaths = {"listing.category", "listing.seller", "buyer"})
    Page<Offer> findByBuyerId(UUID buyerId, Pageable pageable);

    @EntityGraph(attributePaths = {"listing.category", "listing.seller", "buyer"})
    Page<Offer> findByListingSellerId(UUID sellerId, Pageable pageable);
}
