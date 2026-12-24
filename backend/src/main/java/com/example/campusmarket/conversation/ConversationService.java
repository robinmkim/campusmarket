package com.example.campusmarket.conversation;

import com.example.campusmarket.auth.CurrentUser;
import com.example.campusmarket.common.ApiException;
import com.example.campusmarket.common.PageResponse;
import com.example.campusmarket.conversation.ConversationDtos.ConversationResponse;
import com.example.campusmarket.conversation.ConversationDtos.MessagePage;
import com.example.campusmarket.conversation.ConversationDtos.MessageResponse;
import com.example.campusmarket.listing.Listing;
import com.example.campusmarket.listing.ListingRepository;
import com.example.campusmarket.listing.ListingStatus;
import com.example.campusmarket.realtime.RealtimeEvent;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class ConversationService {
    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ListingRepository listings;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ConversationService(ConversationRepository conversations, MessageRepository messages, ListingRepository listings,
            ApplicationEventPublisher events, Clock clock) {
        this.conversations = conversations;
        this.messages = messages;
        this.listings = listings;
        this.events = events;
        this.clock = clock;
    }

    record Opened(ConversationResponse conversation, boolean created) {}

    /** Returns the caller's conversation about a listing, creating it on first contact. */
    @Transactional
    Opened open(UUID listingId, CurrentUser me) {
        Optional<Conversation> existing = conversations.findByListingIdAndBuyerId(listingId, me.id());
        if (existing.isPresent()) {
            return new Opened(respond(existing.get(), me), false);
        }
        Listing listing = listings.findById(listingId)
                .filter(l -> l.getStatus() != ListingStatus.REMOVED)
                .orElseThrow(() -> ApiException.notFound("Listing"));
        if (listing.isSoldBy(me.id())) {
            throw ApiException.badRequest("own_listing", "This is your own listing.");
        }
        if (listing.getStatus() != ListingStatus.ACTIVE) {
            throw ApiException.conflict("listing_not_active", "This item is no longer available.");
        }
        int inserted = conversations.insertIfAbsent(UUID.randomUUID(), listingId, me.id(), listing.getSeller().getId(),
                clock.instant());
        Conversation c = conversations.findByListingIdAndBuyerId(listingId, me.id()).orElseThrow();
        return new Opened(respond(c, me), inserted == 1);
    }

    PageResponse<ConversationResponse> mine(CurrentUser me, int page, int size) {
        Page<Conversation> found = conversations.findMine(me.id(), PageRequest.of(page, size));
        List<UUID> ids = found.getContent().stream().map(Conversation::getId).toList();
        Map<UUID, MessageResponse> latest = ids.isEmpty() ? Map.of() : messages.findLatestIn(ids).stream()
                .collect(Collectors.toMap(Message::getConversationId, MessageResponse::of));
        return PageResponse.of(found, c -> ConversationResponse.of(c, me.id(), latest.get(c.getId())));
    }

    ConversationResponse get(UUID id, CurrentUser me) {
        return respond(visible(conversations.findWithDetailsById(id), me), me);
    }

    MessagePage history(UUID id, Long after, Long before, int limit, CurrentUser me) {
        visible(conversations.findById(id), me);
        if (after != null && before != null) {
            throw ApiException.badRequest("bad_cursor", "Use either after or before, not both.");
        }
        // Ask for one extra row to learn whether there are more without a count query.
        Limit oneExtra = Limit.of(limit + 1);
        List<Message> found = after != null
                ? messages.findByConversationIdAndIdGreaterThanOrderByIdAsc(id, after, oneExtra)
                : messages.findByConversationIdAndIdLessThanOrderByIdDesc(id, before == null ? Long.MAX_VALUE : before,
                        oneExtra);
        boolean hasMore = found.size() > limit;
        List<Message> page = hasMore ? found.subList(0, limit) : found;
        if (after == null) {
            page = page.reversed();
        }
        return new MessagePage(page.stream().map(MessageResponse::of).toList(), hasMore);
    }

    @Transactional
    MessageResponse send(UUID id, String body, CurrentUser me) {
        // The lock makes sends in one conversation take turns. Ids are handed out at insert, not commit, so without
        // it message 11 could become visible before message 10, and a client polling "after=11" would never see 10.
        Conversation c = visible(conversations.lockById(id), me);
        Instant now = clock.instant();
        Message saved = messages.save(new Message(id, me.id(), body.strip(), now));
        c.messageSentAt(now);
        MessageResponse response = MessageResponse.of(saved);
        // The sender is a recipient too, so their other tabs stay in step.
        events.publishEvent(new RealtimeEvent(Set.of(c.getBuyer().getId(), c.getSeller().getId()), "message.created",
                response));
        return response;
    }

    private ConversationResponse respond(Conversation c, CurrentUser me) {
        MessageResponse last = messages.findLatestIn(List.of(c.getId())).stream().findFirst().map(MessageResponse::of)
                .orElse(null);
        return ConversationResponse.of(c, me.id(), last);
    }

    /** Outsiders get 404, not 403, so ids cannot be probed for existence. */
    private static Conversation visible(Optional<Conversation> c, CurrentUser me) {
        return c.filter(x -> x.includes(me.id())).orElseThrow(() -> ApiException.notFound("Conversation"));
    }
}
