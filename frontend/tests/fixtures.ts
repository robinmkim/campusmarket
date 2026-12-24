import type { Conversation, Listing, Message, Offer } from "@/lib/types";

export const listing = (over: Partial<Listing> = {}): Listing => ({
  id: "11111111-1111-1111-1111-111111111111",
  title: "Desk lamp",
  description: "Bright",
  category: { slug: "furniture", name: "Furniture" },
  condition: "GOOD",
  priceCents: 1250,
  status: "ACTIVE",
  seller: { id: "s", displayName: "Sam Seller" },
  createdAt: "2030-01-01T12:00:00Z",
  updatedAt: "2030-01-01T12:00:00Z",
  mine: false,
  favorite: false,
  ...over,
});

const summary = { id: listing().id, title: "Desk lamp", category: "furniture", priceCents: 1250, status: "ACTIVE" } as const;

export const offer = (over: Partial<Offer> = {}): Offer => ({
  id: "o1",
  listing: summary,
  buyer: { id: "b", displayName: "Bo Buyer" },
  seller: { id: "s", displayName: "Sam Seller" },
  amountCents: 1000,
  status: "PENDING",
  createdAt: "2030-01-01T12:00:00Z",
  decidedAt: null,
  ...over,
});

export const conversation: Conversation = {
  id: "c1",
  listing: summary,
  otherPerson: { id: "s", displayName: "Sam Seller" },
  iAmSeller: false,
  createdAt: "2030-01-01T12:00:00Z",
  lastMessage: null,
};

export const message = (id: number, body = `m${id}`, senderId = "s"): Message => ({
  id, body, senderId, conversationId: "c1", createdAt: "2030-01-01T12:00:00Z",
});

/** Replaces fetch with a handler and records what was sent. */
export function mockFetch(handler: (method: string, url: string, body: unknown) => { status?: number; body?: unknown }) {
  const calls: { method: string; url: string; body: unknown }[] = [];
  global.fetch = jest.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const call = {
      method: init?.method ?? "GET",
      url: String(input),
      body: init?.body ? (JSON.parse(String(init.body)) as unknown) : undefined,
    };
    calls.push(call);
    const { status = 200, body } = handler(call.method, call.url, call.body);
    return { ok: status < 400, status, json: async () => body } as Response;
  }) as typeof fetch;
  return calls;
}
