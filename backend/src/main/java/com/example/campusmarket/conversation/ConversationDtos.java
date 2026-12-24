package com.example.campusmarket.conversation;

import com.example.campusmarket.listing.Listing;
import com.example.campusmarket.listing.ListingDtos.PersonResponse;
import com.example.campusmarket.listing.ListingStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ConversationDtos {
    private ConversationDtos() {}

    public record SendMessageRequest(
            @NotBlank(message = "Write a message") @Size(max = 2000, message = "Use 2000 characters or fewer")
            String body) {}

    public record MessageResponse(long id, UUID conversationId, UUID senderId, String body, Instant createdAt) {
        static MessageResponse of(Message m) {
            return new MessageResponse(m.getId(), m.getConversationId(), m.getSenderId(), m.getBody(), m.getCreatedAt());
        }
    }

    public record ListingSummary(UUID id, String title, String category, int priceCents, ListingStatus status) {
        public static ListingSummary of(Listing l) {
            return new ListingSummary(l.getId(), l.getTitle(), l.getCategory().getSlug(), l.getPriceCents(),
                    l.getStatus());
        }
    }

    public record ConversationResponse(UUID id, ListingSummary listing, PersonResponse otherPerson, boolean iAmSeller,
            Instant createdAt, MessageResponse lastMessage) {
        static ConversationResponse of(Conversation c, UUID me, MessageResponse last) {
            return new ConversationResponse(c.getId(), ListingSummary.of(c.getListing()),
                    PersonResponse.of(c.otherThan(me)), c.getSeller().getId().equals(me), c.getCreatedAt(), last);
        }
    }

    /** Oldest first. {@code hasMore} means more exist in the direction that was asked for. */
    public record MessagePage(List<MessageResponse> items, boolean hasMore) {}
}
