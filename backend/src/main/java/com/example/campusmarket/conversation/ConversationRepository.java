package com.example.campusmarket.conversation;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    @Modifying
    @Query(value = "insert into conversations (id, listing_id, buyer_id, seller_id, created_at) "
            + "values (:id, :listingId, :buyerId, :sellerId, :now) on conflict (listing_id, buyer_id) do nothing",
            nativeQuery = true)
    int insertIfAbsent(UUID id, UUID listingId, UUID buyerId, UUID sellerId, Instant now);

    @EntityGraph(attributePaths = {"listing.category", "buyer", "seller"})
    Optional<Conversation> findByListingIdAndBuyerId(UUID listingId, UUID buyerId);

    @EntityGraph(attributePaths = {"listing.category", "buyer", "seller"})
    Optional<Conversation> findWithDetailsById(UUID id);

    /** A seller does not see a conversation until the buyer has actually written something. */
    @EntityGraph(attributePaths = {"listing.category", "buyer", "seller"})
    @Query("select c from Conversation c where c.buyer.id = :me or (c.seller.id = :me and c.lastMessageAt is not null) "
            + "order by coalesce(c.lastMessageAt, c.createdAt) desc, c.id")
    Page<Conversation> findMine(UUID me, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Conversation c where c.id = :id")
    Optional<Conversation> lockById(UUID id);
}
