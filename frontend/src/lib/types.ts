/** Mirrors the API's JSON. See docs/openapi.yaml. */
export type Condition = "NEW" | "LIKE_NEW" | "GOOD" | "FAIR";
export type ListingStatus = "ACTIVE" | "RESERVED" | "SOLD" | "REMOVED";
export type OfferStatus = "PENDING" | "ACCEPTED" | "REJECTED" | "WITHDRAWN";

export type Me = { id: string; email: string; displayName: string };
export type Person = { id: string; displayName: string };
export type Category = { slug: string; name: string };

export type Listing = {
  id: string;
  title: string;
  description: string;
  category: Category;
  condition: Condition;
  priceCents: number;
  status: ListingStatus;
  seller: Person;
  createdAt: string;
  updatedAt: string;
  mine: boolean;
  favorite: boolean;
};

export type ListingSummary = {
  id: string;
  title: string;
  category: string;
  priceCents: number;
  status: ListingStatus;
};

export type Page<T> = { items: T[]; page: number; size: number; totalItems: number; totalPages: number };

export type Message = { id: number; conversationId: string; senderId: string; body: string; createdAt: string };
export type MessagePage = { items: Message[]; hasMore: boolean };
export type Conversation = {
  id: string;
  listing: ListingSummary;
  otherPerson: Person;
  iAmSeller: boolean;
  createdAt: string;
  lastMessage: Message | null;
};

export type Offer = {
  id: string;
  listing: ListingSummary;
  buyer: Person;
  seller: Person;
  amountCents: number;
  status: OfferStatus;
  createdAt: string;
  decidedAt: string | null;
};

export type LiveEvent =
  | { type: "ready" }
  | { type: "message.created"; data: Message }
  | { type: "offer.changed"; data: { offerId: string; listingId: string; status: OfferStatus } };
