package com.example.campusmarket.favorite;

import com.example.campusmarket.auth.CurrentUser;
import com.example.campusmarket.common.PageResponse;
import com.example.campusmarket.listing.ListingDtos.ListingResponse;
import com.example.campusmarket.listing.ListingService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** PUT and DELETE are idempotent: repeating either leaves the same state and returns the same 204. */
@RestController
@RequestMapping("/api/v1")
class FavoriteController {
    private final FavoriteRepository favorites;
    private final ListingService listings;
    private final Clock clock;

    FavoriteController(FavoriteRepository favorites, ListingService listings, Clock clock) {
        this.favorites = favorites;
        this.listings = listings;
        this.clock = clock;
    }

    @PutMapping("/listings/{id}/favorite")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void add(@PathVariable UUID id, CurrentUser me) {
        listings.get(id, Optional.of(me)); // 404 if missing or not visible to the caller
        favorites.add(me.id(), id, clock.instant());
    }

    @DeleteMapping("/listings/{id}/favorite")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void remove(@PathVariable UUID id, CurrentUser me) {
        favorites.remove(me.id(), id);
    }

    @GetMapping("/me/favorites")
    public PageResponse<ListingResponse> mine(CurrentUser me,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
            @RequestParam(defaultValue = "24") @Min(1) @Max(50) int size) {
        return listings.favoritesOf(me, page, size);
    }
}
