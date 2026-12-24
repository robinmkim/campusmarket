package com.example.campusmarket.offer;

import com.example.campusmarket.conversation.ConversationDtos.ListingSummary;
import com.example.campusmarket.listing.ListingDtos.PersonResponse;
import com.example.campusmarket.listing.ListingStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public final class OfferDtos {
    private OfferDtos() {}

    public record OfferRequest(
            @NotNull(message = "Enter an amount") @Min(value = 1, message = "Offer at least $0.01")
            @Max(value = 1_000_000, message = "Offers cannot be over $10,000") Integer amountCents) {}

    public record StatusRequest(@NotNull(message = "Choose a status") ListingStatus status) {}

    public enum Box {
        SENT, RECEIVED
    }

    public record OfferResponse(UUID id, ListingSummary listing, PersonResponse buyer, PersonResponse seller,
            int amountCents, OfferStatus status, Instant createdAt, Instant decidedAt) {
        static OfferResponse of(Offer o) {
            return new OfferResponse(o.getId(), ListingSummary.of(o.getListing()), PersonResponse.of(o.getBuyer()),
                    PersonResponse.of(o.getListing().getSeller()), o.getAmountCents(), o.getStatus(), o.getCreatedAt(),
                    o.getDecidedAt());
        }
    }

    /** Pushed over WebSocket. Clients refetch what they show rather than trusting a partial payload. */
    public record OfferChanged(UUID offerId, UUID listingId, OfferStatus status) {}
}
