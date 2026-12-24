package com.example.campusmarket.listing;

/**
 * ACTIVE to RESERVED happens only by accepting an offer. REMOVED is a soft delete, so conversations and offers that
 * refer to the listing stay readable.
 */
public enum ListingStatus {
    ACTIVE, RESERVED, SOLD, REMOVED
}
