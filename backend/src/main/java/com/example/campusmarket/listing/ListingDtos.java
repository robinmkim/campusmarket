package com.example.campusmarket.listing;

import com.example.campusmarket.auth.User;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class ListingDtos {
    private ListingDtos() {}

    /** Used for both create and edit. Seller and status are absent on purpose: clients cannot set them here. */
    public record ListingRequest(
            @NotBlank(message = "Give it a title") @Size(max = 100, message = "Use 100 characters or fewer")
            String title,
            @NotBlank(message = "Describe the item") @Size(max = 2000, message = "Use 2000 characters or fewer")
            String description,
            @NotBlank(message = "Choose a category") String category,
            @NotNull(message = "Choose a condition") ItemCondition condition,
            @NotNull(message = "Enter a price") @Min(value = 0, message = "Price cannot be negative")
            @Max(value = 1_000_000, message = "Price cannot be over $10,000") Integer priceCents) {}

    public enum Sort {
        NEWEST, PRICE_ASC, PRICE_DESC
    }

    public record SearchQuery(
            @Size(max = 100, message = "Search is limited to 100 characters") String q,
            String category,
            ItemCondition condition,
            @PositiveOrZero(message = "Cannot be negative") Integer minPriceCents,
            @PositiveOrZero(message = "Cannot be negative") Integer maxPriceCents,
            Sort sort,
            @Min(value = 0, message = "Cannot be negative") @Max(value = 1000, message = "Must be 1000 or less")
            Integer page,
            @Min(value = 1, message = "Must be at least 1") @Max(value = 50, message = "Must be 50 or less")
            Integer size) {
        public SearchQuery {
            sort = sort == null ? Sort.NEWEST : sort;
            page = page == null ? 0 : page;
            size = size == null ? 24 : size;
        }

        @AssertTrue(message = "Minimum price is above maximum price")
        public boolean isPriceRangeOrdered() {
            return minPriceCents == null || maxPriceCents == null || minPriceCents <= maxPriceCents;
        }
    }

    public record CategoryResponse(String slug, String name) {
        public static CategoryResponse of(Category c) {
            return new CategoryResponse(c.getSlug(), c.getName());
        }
    }

    /** What other people may see about a user: never the email address. */
    public record PersonResponse(UUID id, String displayName) {
        public static PersonResponse of(User u) {
            return new PersonResponse(u.getId(), u.getDisplayName());
        }
    }

    /** {@code mine} and {@code favorite} are relative to the caller and false for anonymous requests. */
    public record ListingResponse(UUID id, String title, String description, CategoryResponse category,
            ItemCondition condition, int priceCents, ListingStatus status, PersonResponse seller, Instant createdAt,
            Instant updatedAt, boolean mine, boolean favorite) {
        static ListingResponse of(Listing l, UUID viewerId, boolean favorite) {
            return new ListingResponse(l.getId(), l.getTitle(), l.getDescription(),
                    CategoryResponse.of(l.getCategory()), l.getCondition(), l.getPriceCents(), l.getStatus(),
                    PersonResponse.of(l.getSeller()), l.getCreatedAt(), l.getUpdatedAt(), l.isSoldBy(viewerId),
                    favorite);
        }
    }
}
