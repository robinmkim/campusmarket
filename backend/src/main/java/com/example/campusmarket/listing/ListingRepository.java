package com.example.campusmarket.listing;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ListingRepository extends JpaRepository<Listing, UUID>, JpaSpecificationExecutor<Listing> {

    // The entity graphs join seller and category, avoiding one extra query per row (N+1).
    @Override
    @EntityGraph(attributePaths = {"seller", "category"})
    Page<Listing> findAll(Specification<Listing> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"seller", "category"})
    Optional<Listing> findWithDetailsById(UUID id);

    @EntityGraph(attributePaths = {"seller", "category"})
    Page<Listing> findBySellerIdAndStatusNot(UUID sellerId, ListingStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"seller", "category"})
    @Query("select l from Listing l where l.status <> com.example.campusmarket.listing.ListingStatus.REMOVED "
            + "and exists (select 1 from Favorite f where f.id.listingId = l.id and f.id.userId = :userId)")
    Page<Listing> findFavoritesOf(UUID userId, Pageable pageable);

    /**
     * Takes a row lock held until commit. Every change to a listing's status or offers goes through this lock, so
     * those changes happen one at a time per listing. Call it before loading the listing any other way in the same
     * transaction: Hibernate would otherwise hand back the copy it already has, read before the lock was granted.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Listing l where l.id = :id")
    Optional<Listing> lockById(UUID id);
}
