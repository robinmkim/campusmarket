package com.example.campusmarket.offer;

import com.example.campusmarket.auth.CurrentUser;
import com.example.campusmarket.common.PageResponse;
import com.example.campusmarket.listing.ListingDtos.ListingResponse;
import com.example.campusmarket.offer.OfferDtos.OfferRequest;
import com.example.campusmarket.offer.OfferDtos.OfferResponse;
import com.example.campusmarket.offer.OfferDtos.StatusRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class DealController {
    private final DealService deals;

    DealController(DealService deals) {
        this.deals = deals;
    }

    @PostMapping("/listings/{listingId}/offers")
    @ResponseStatus(HttpStatus.CREATED)
    OfferResponse make(@PathVariable UUID listingId, @Valid @RequestBody OfferRequest body, CurrentUser me) {
        return deals.make(listingId, body.amountCents(), me);
    }

    @GetMapping("/me/offers")
    PageResponse<OfferResponse> mine(CurrentUser me, @RequestParam OfferDtos.Box box,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(50) int size) {
        return deals.mine(me, box, page, size);
    }

    @PostMapping("/offers/{id}/accept")
    OfferResponse accept(@PathVariable UUID id, CurrentUser me) {
        return deals.accept(id, me);
    }

    @PostMapping("/offers/{id}/reject")
    OfferResponse reject(@PathVariable UUID id, CurrentUser me) {
        return deals.reject(id, me);
    }

    @PostMapping("/offers/{id}/withdraw")
    OfferResponse withdraw(@PathVariable UUID id, CurrentUser me) {
        return deals.withdraw(id, me);
    }

    @PatchMapping("/listings/{id}/status")
    ListingResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody StatusRequest body, CurrentUser me) {
        return deals.changeListingStatus(id, body.status(), me);
    }

    @DeleteMapping("/listings/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable UUID id, CurrentUser me) {
        deals.removeListing(id, me);
    }
}
