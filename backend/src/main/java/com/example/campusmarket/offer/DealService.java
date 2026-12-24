package com.example.campusmarket.offer;

import com.example.campusmarket.auth.CurrentUser;
import com.example.campusmarket.auth.User;
import com.example.campusmarket.auth.UserRepository;
import com.example.campusmarket.common.ApiException;
import com.example.campusmarket.common.PageResponse;
import com.example.campusmarket.listing.Listing;
import com.example.campusmarket.listing.ListingDtos.ListingResponse;
import com.example.campusmarket.listing.ListingRepository;
import com.example.campusmarket.listing.ListingService;
import com.example.campusmarket.listing.ListingStatus;
import com.example.campusmarket.offer.OfferDtos.OfferChanged;
import com.example.campusmarket.offer.OfferDtos.OfferResponse;
import com.example.campusmarket.realtime.RealtimeEvent;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Offers and listing status change together, so they live together.
 *
 * <p>Every write here first locks the listing row and only then reads the state it decides on. That gives a single
 * lock per operation (no lock-ordering deadlocks) and means "is this still pending?" cannot go stale before commit.
 * The partial unique indexes in V1__schema.sql back this up if some future code path forgets the lock.
 */
@Service
@Transactional
class DealService {
    private final OfferRepository offers;
    private final ListingRepository listings;
    private final ListingService listingService;
    private final UserRepository users;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    DealService(OfferRepository offers, ListingRepository listings, ListingService listingService, UserRepository users,
            ApplicationEventPublisher events, Clock clock) {
        this.offers = offers;
        this.listings = listings;
        this.listingService = listingService;
        this.users = users;
        this.events = events;
        this.clock = clock;
    }

    OfferResponse make(UUID listingId, int amountCents, CurrentUser me) {
        Listing listing = listings.lockById(listingId)
                .filter(l -> l.getStatus() != ListingStatus.REMOVED)
                .orElseThrow(() -> ApiException.notFound("Listing"));
        if (listing.isSoldBy(me.id())) {
            throw ApiException.badRequest("own_listing", "You cannot make an offer on your own listing.");
        }
        requireActive(listing);
        if (offers.existsByListingIdAndBuyerIdAndStatus(listingId, me.id(), OfferStatus.PENDING)) {
            throw ApiException.conflict("offer_pending",
                    "You already have a pending offer here. Withdraw it to make a new one.");
        }
        User buyer = users.findById(me.id()).orElseThrow(() -> ApiException.notFound("Account"));
        Offer offer = offers.save(new Offer(listing, buyer, amountCents, clock.instant()));
        announce(offer);
        return OfferResponse.of(offer);
    }

    /** Accepts one offer, rejects the rest and reserves the item, all or nothing. */
    OfferResponse accept(UUID offerId, CurrentUser me) {
        Offer offer = lockPending(offerId, me, true);
        Listing listing = offer.getListing();
        requireActive(listing);
        Instant now = clock.instant();
        for (Offer other : offers.findByListingIdAndStatusIn(listing.getId(), Set.of(OfferStatus.PENDING))) {
            if (!other.getId().equals(offerId)) {
                decide(other, OfferStatus.REJECTED, now);
            }
        }
        decide(offer, OfferStatus.ACCEPTED, now);
        listing.changeStatus(ListingStatus.RESERVED, now);
        return OfferResponse.of(offer);
    }

    OfferResponse reject(UUID offerId, CurrentUser me) {
        Offer offer = lockPending(offerId, me, true);
        decide(offer, OfferStatus.REJECTED, clock.instant());
        return OfferResponse.of(offer);
    }

    OfferResponse withdraw(UUID offerId, CurrentUser me) {
        Offer offer = lockPending(offerId, me, false);
        decide(offer, OfferStatus.WITHDRAWN, clock.instant());
        return OfferResponse.of(offer);
    }

    @Transactional(readOnly = true)
    PageResponse<OfferResponse> mine(CurrentUser me, OfferDtos.Box box, int page, int size) {
        PageRequest newest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        return PageResponse.of(box == OfferDtos.Box.SENT
                ? offers.findByBuyerId(me.id(), newest)
                : offers.findByListingSellerId(me.id(), newest), OfferResponse::of);
    }

    /** Seller marks an item sold, or puts a reserved item back up when the deal falls through. */
    ListingResponse changeListingStatus(UUID listingId, ListingStatus next, CurrentUser me) {
        Listing listing = listingService.lockOwned(listingId, me);
        ListingStatus from = listing.getStatus();
        boolean allowed = switch (next) {
            case SOLD -> from == ListingStatus.ACTIVE || from == ListingStatus.RESERVED;
            case ACTIVE -> from == ListingStatus.RESERVED;
            case RESERVED, REMOVED -> false; // accept an offer, or DELETE the listing, instead
        };
        if (!allowed) {
            throw ApiException.conflict("bad_transition", "A listing cannot go from " + from + " to " + next + ".");
        }
        Instant now = clock.instant();
        // Selling settles open offers but keeps the accepted one; relisting cancels the accepted one.
        closeOffers(listing, next == ListingStatus.SOLD ? OfferStatus.PENDING : OfferStatus.ACCEPTED, now);
        listing.changeStatus(next, now);
        return listingService.respond(listing, me.id());
    }

    void removeListing(UUID listingId, CurrentUser me) {
        Listing listing = listingService.lockOwned(listingId, me);
        if (listing.getStatus() == ListingStatus.REMOVED) {
            return; // deleting twice is fine
        }
        if (listing.getStatus() == ListingStatus.SOLD) {
            throw ApiException.conflict("listing_sold", "Sold listings are kept as a record and cannot be deleted.");
        }
        Instant now = clock.instant();
        closeOffers(listing, OfferStatus.PENDING, now);
        closeOffers(listing, OfferStatus.ACCEPTED, now);
        listing.changeStatus(ListingStatus.REMOVED, now);
    }

    private void closeOffers(Listing listing, OfferStatus from, Instant now) {
        List<Offer> open = offers.findByListingIdAndStatusIn(listing.getId(), Set.of(from));
        open.forEach(o -> decide(o, OfferStatus.REJECTED, now));
    }

    private Offer lockPending(UUID offerId, CurrentUser me, boolean asSeller) {
        UUID listingId = offers.findListingIdOf(offerId).orElseThrow(() -> ApiException.notFound("Offer"));
        Listing listing = listings.lockById(listingId).orElseThrow();
        // Loaded after the lock: under READ COMMITTED this query sees whatever the previous lock holder committed.
        Offer offer = offers.findById(offerId).orElseThrow();
        boolean isSeller = listing.isSoldBy(me.id());
        boolean isBuyer = offer.getBuyer().getId().equals(me.id());
        if (!isSeller && !isBuyer) {
            throw ApiException.notFound("Offer");
        }
        if (asSeller != isSeller) {
            throw ApiException.forbidden(asSeller
                    ? "Only the seller can accept or reject an offer."
                    : "Only the buyer can withdraw an offer.");
        }
        if (offer.getStatus() != OfferStatus.PENDING) {
            throw ApiException.conflict("offer_not_pending",
                    "This offer was already " + offer.getStatus().name().toLowerCase(java.util.Locale.ROOT) + ".");
        }
        return offer;
    }

    private static void requireActive(Listing listing) {
        if (listing.getStatus() != ListingStatus.ACTIVE) {
            throw ApiException.conflict("listing_not_active", "This item is no longer available.");
        }
    }

    private void decide(Offer offer, OfferStatus next, Instant now) {
        offer.decide(next, now);
        announce(offer);
    }

    private void announce(Offer offer) {
        events.publishEvent(new RealtimeEvent(
                Set.of(offer.getBuyer().getId(), offer.getListing().getSeller().getId()), "offer.changed",
                new OfferChanged(offer.getId(), offer.getListing().getId(), offer.getStatus())));
    }
}
