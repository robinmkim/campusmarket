package com.example.campusmarket.listing;

import com.example.campusmarket.auth.CurrentUser;
import com.example.campusmarket.common.PageResponse;
import com.example.campusmarket.listing.ListingDtos.CategoryResponse;
import com.example.campusmarket.listing.ListingDtos.ListingRequest;
import com.example.campusmarket.listing.ListingDtos.ListingResponse;
import com.example.campusmarket.listing.ListingDtos.SearchQuery;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class ListingController {
    private final ListingService listings;

    ListingController(ListingService listings) {
        this.listings = listings;
    }

    @GetMapping("/categories")
    @SecurityRequirements
    List<CategoryResponse> categories() {
        return listings.categories();
    }

    @GetMapping("/listings")
    @SecurityRequirements
    PageResponse<ListingResponse> search(@Valid @ParameterObject SearchQuery query, Optional<CurrentUser> viewer) {
        return listings.search(query, viewer);
    }

    @GetMapping("/listings/{id}")
    @SecurityRequirements
    ListingResponse get(@PathVariable UUID id, Optional<CurrentUser> viewer) {
        return listings.get(id, viewer);
    }

    @PostMapping("/listings")
    ResponseEntity<ListingResponse> create(@Valid @RequestBody ListingRequest body, CurrentUser me) {
        ListingResponse created = listings.create(body, me);
        return ResponseEntity.created(URI.create("/api/v1/listings/" + created.id())).body(created);
    }

    @PutMapping("/listings/{id}")
    ListingResponse edit(@PathVariable UUID id, @Valid @RequestBody ListingRequest body, CurrentUser me) {
        return listings.edit(id, body, me);
    }

    @GetMapping("/me/listings")
    PageResponse<ListingResponse> mine(CurrentUser me,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
            @RequestParam(defaultValue = "24") @Min(1) @Max(50) int size) {
        return listings.sellingBy(me, page, size);
    }
}
