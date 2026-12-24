import type { Condition, ListingStatus, OfferStatus } from "./types";

export const CONDITIONS: Record<Condition, string> = { NEW: "New", LIKE_NEW: "Like new", GOOD: "Good", FAIR: "Fair" };

export const LISTING_STATUS: Record<ListingStatus, string> = {
  ACTIVE: "Available",
  RESERVED: "Reserved",
  SOLD: "Sold",
  REMOVED: "Taken down",
};

export const OFFER_STATUS: Record<OfferStatus, string> = {
  PENDING: "Waiting for an answer",
  ACCEPTED: "Accepted",
  REJECTED: "Declined",
  WITHDRAWN: "Withdrawn",
};
