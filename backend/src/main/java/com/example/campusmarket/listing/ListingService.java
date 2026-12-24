package com.example.campusmarket.listing;

import com.example.campusmarket.auth.CurrentUser;
import com.example.campusmarket.auth.UserRepository;
import com.example.campusmarket.common.ApiException;
import com.example.campusmarket.common.PageResponse;
import com.example.campusmarket.favorite.FavoriteRepository;
import com.example.campusmarket.listing.ListingDtos.CategoryResponse;
import com.example.campusmarket.listing.ListingDtos.ListingRequest;
import com.example.campusmarket.listing.ListingDtos.ListingResponse;
import com.example.campusmarket.listing.ListingDtos.SearchQuery;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ListingService {
    private final ListingRepository listings;
    private final CategoryRepository categories;
    private final FavoriteRepository favorites;
    private final UserRepository users;
    private final Clock clock;

    ListingService(ListingRepository listings, CategoryRepository categories, FavoriteRepository favorites,
            UserRepository users, Clock clock) {
        this.listings = listings;
        this.categories = categories;
        this.favorites = favorites;
        this.users = users;
        this.clock = clock;
    }

    public List<CategoryResponse> categories() {
        return categories.findAllByOrderById().stream().map(CategoryResponse::of).toList();
    }

    public PageResponse<ListingResponse> search(SearchQuery query, Optional<CurrentUser> viewer) {
        PageRequest page = PageRequest.of(query.page(), query.size(), ListingSearch.order(query.sort()));
        return respond(listings.findAll(ListingSearch.matching(query), page), viewer.map(CurrentUser::id).orElse(null));
    }

    public PageResponse<ListingResponse> sellingBy(CurrentUser me, int page, int size) {
        return respond(listings.findBySellerIdAndStatusNot(me.id(), ListingStatus.REMOVED, newest(page, size)), me.id());
    }

    public PageResponse<ListingResponse> favoritesOf(CurrentUser me, int page, int size) {
        return respond(listings.findFavoritesOf(me.id(), newest(page, size)), me.id());
    }

    public ListingResponse get(UUID id, Optional<CurrentUser> viewer) {
        UUID viewerId = viewer.map(CurrentUser::id).orElse(null);
        Listing listing = listings.findWithDetailsById(id)
                .filter(l -> l.getStatus() != ListingStatus.REMOVED || l.isSoldBy(viewerId))
                .orElseThrow(() -> ApiException.notFound("Listing"));
        return respond(listing, viewerId);
    }

    @Transactional
    public ListingResponse create(ListingRequest req, CurrentUser me) {
        Listing listing = new Listing(users.findById(me.id()).orElseThrow(() -> ApiException.notFound("Account")),
                category(req.category()), req.title(), req.description(), req.condition(), req.priceCents(),
                clock.instant());
        return respond(listings.save(listing), me.id());
    }

    @Transactional
    public ListingResponse edit(UUID id, ListingRequest req, CurrentUser me) {
        Listing listing = lockOwned(id, me);
        if (listing.getStatus() != ListingStatus.ACTIVE) {
            throw ApiException.conflict("listing_not_active", "Only active listings can be edited.");
        }
        listing.edit(category(req.category()), req.title(), req.description(), req.condition(), req.priceCents(),
                clock.instant());
        return respond(listing, me.id());
    }

    /** Locks a listing for change, checking that the caller is its seller. Must run inside a transaction. */
    public Listing lockOwned(UUID id, CurrentUser me) {
        Listing listing = listings.lockById(id).orElseThrow(() -> ApiException.notFound("Listing"));
        if (!listing.isSoldBy(me.id())) {
            throw listing.getStatus() == ListingStatus.REMOVED
                    ? ApiException.notFound("Listing")
                    : ApiException.forbidden("Only the seller can change this listing.");
        }
        return listing;
    }

    public ListingResponse respond(Listing listing, UUID viewerId) {
        boolean favorite = viewerId != null && !favorites.favoriteIdsAmong(viewerId, List.of(listing.getId())).isEmpty();
        return ListingResponse.of(listing, viewerId, favorite);
    }

    private PageResponse<ListingResponse> respond(Page<Listing> page, UUID viewerId) {
        List<UUID> ids = page.getContent().stream().map(Listing::getId).toList();
        // One query for the whole page rather than one per listing.
        Set<UUID> favoriteIds = viewerId == null || ids.isEmpty() ? Set.of() : favorites.favoriteIdsAmong(viewerId, ids);
        return PageResponse.of(page, l -> ListingResponse.of(l, viewerId, favoriteIds.contains(l.getId())));
    }

    private Category category(String slug) {
        return categories.findBySlug(slug)
                .orElseThrow(() -> ApiException.badRequest("unknown_category", "Choose one of the listed categories."));
    }

    private static PageRequest newest(int page, int size) {
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
    }
}
