package com.example.campusmarket.listing;

import com.example.campusmarket.listing.ListingDtos.SearchQuery;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

/** Turns search parameters into a typed query. User text is only ever a bound parameter, never SQL. */
final class ListingSearch {
    private ListingSearch() {}

    static Specification<Listing> matching(SearchQuery s) {
        return (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(cb.equal(root.get("status"), ListingStatus.ACTIVE));
            for (String word : words(s.q())) {
                String pattern = "%" + escapeLike(word) + "%";
                all.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern, '\\'),
                        cb.like(cb.lower(root.get("description")), pattern, '\\')));
            }
            if (s.category() != null && !s.category().isBlank()) {
                all.add(cb.equal(root.get("category").get("slug"), s.category()));
            }
            if (s.condition() != null) {
                all.add(cb.equal(root.get("condition"), s.condition()));
            }
            if (s.minPriceCents() != null) {
                all.add(cb.greaterThanOrEqualTo(root.get("priceCents"), s.minPriceCents()));
            }
            if (s.maxPriceCents() != null) {
                all.add(cb.lessThanOrEqualTo(root.get("priceCents"), s.maxPriceCents()));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
    }

    /** Every sort ends with the id, so rows with equal keys do not jump between pages. */
    static Sort order(ListingDtos.Sort sort) {
        Sort main = switch (sort) {
            case NEWEST -> Sort.by(Sort.Direction.DESC, "createdAt");
            case PRICE_ASC -> Sort.by(Sort.Direction.ASC, "priceCents");
            case PRICE_DESC -> Sort.by(Sort.Direction.DESC, "priceCents");
        };
        return main.and(Sort.by("id"));
    }

    static List<String> words(String q) {
        if (q == null) {
            return List.of();
        }
        return List.of(q.replace("\0", "").strip().toLowerCase(Locale.ROOT).split("\\s+")).stream()
                .filter(w -> !w.isEmpty()).distinct().limit(8).toList();
    }

    /** Without this, a search for "100%" or "_" would act as a wildcard. */
    static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
