import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { AuthForm } from "@/components/auth-form";
import { BuyerActions } from "@/components/buyer-actions";
import { ListingForm } from "@/components/listing-form";
import { LogoutButton } from "@/components/logout-button";
import { OfferRow } from "@/components/offer-row";
import { OwnerActions } from "@/components/owner-actions";
import { Flyer } from "@/components/flyer";
import { Pager } from "@/components/pager";
import { listing, mockFetch, offer } from "./fixtures";

const router = { push: jest.fn(), refresh: jest.fn() };
jest.mock("next/navigation", () => ({ useRouter: () => router }));
beforeEach(() => jest.clearAllMocks());

const problem = (status: number, code: string, detail: string, errors = {}) => ({ status, body: { code, detail, errors } });
const categories = [{ slug: "furniture", name: "Furniture" }, { slug: "bikes", name: "Bikes" }];

describe("AuthForm", () => {
  test("logs in and continues to the requested page", async () => {
    const calls = mockFetch(() => ({ body: {} }));
    const done = jest.fn();
    render(<AuthForm mode="login" next="/offers" onDone={done} />);
    expect(screen.queryByLabelText("Display name")).not.toBeInTheDocument();
    await userEvent.type(screen.getByLabelText("Campus email"), "a@campus.example");
    await userEvent.type(screen.getByLabelText("Password"), "long-enough-pw");
    await userEvent.click(screen.getByRole("button", { name: "Log in" }));
    expect(calls).toEqual([{ method: "POST", url: "/api/session/login",
      body: { email: "a@campus.example", password: "long-enough-pw" } }]);
    expect(done).toHaveBeenCalledWith("/offers");
  });

  test("shows field errors next to their fields and lets you try again", async () => {
    mockFetch(() => problem(400, "validation_failed", "Some fields need fixing.", { password: "Use 10 to 72 characters" }));
    render(<AuthForm mode="signup" next="/" onDone={jest.fn()} />);
    await userEvent.click(screen.getByRole("button", { name: "Create account" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Some fields need fixing.");
    expect(screen.getByLabelText("Password")).toHaveAccessibleDescription(/Use 10 to 72 characters/);
    expect(screen.getByLabelText("Password")).toBeInvalid();
    expect(screen.getByRole("button", { name: "Create account" })).toBeEnabled();
  });
});

test("logging out only leaves the page if it worked", async () => {
  const done = jest.fn();
  mockFetch(() => ({ status: 502 }));
  render(<LogoutButton onDone={done} />);
  await userEvent.click(screen.getByRole("button", { name: "Log out" }));
  expect(await screen.findByText(/Still logged in/)).toBeInTheDocument();
  expect(done).not.toHaveBeenCalled();
  mockFetch(() => ({ status: 204 }));
  await userEvent.click(screen.getByRole("button"));
  expect(done).toHaveBeenCalled();
});

describe("ListingForm", () => {
  test("posts cents and opens the new listing", async () => {
    const calls = mockFetch(() => ({ status: 201, body: listing({ id: "new-id" }) }));
    render(<ListingForm categories={categories} />);
    await userEvent.type(screen.getByLabelText("Title"), "Lamp");
    await userEvent.type(screen.getByLabelText("Description"), "Works");
    await userEvent.selectOptions(screen.getByLabelText("Category"), "Bikes");
    await userEvent.selectOptions(screen.getByLabelText("Condition"), "Like new");
    await userEvent.type(screen.getByLabelText("Price in dollars"), "19.99");
    await userEvent.click(screen.getByRole("button", { name: "Post listing" }));
    expect(calls[0]).toEqual({ method: "POST", url: "/api/v1/listings",
      body: { title: "Lamp", description: "Works", category: "bikes", condition: "LIKE_NEW", priceCents: 1999 } });
    expect(router.push).toHaveBeenCalledWith("/listings/new-id");
  });

  test("stops an unreadable price before calling the server", async () => {
    const calls = mockFetch(() => ({}));
    render(<ListingForm categories={categories} />);
    await userEvent.type(screen.getByLabelText("Price in dollars"), "cheap");
    await userEvent.click(screen.getByRole("button", { name: "Post listing" }));
    expect(screen.getByLabelText("Price in dollars")).toHaveAccessibleDescription(/like 25 or 12.50/);
    expect(calls).toHaveLength(0);
  });

  test("editing starts from the current values and saves with PUT", async () => {
    const calls = mockFetch(() => problem(409, "listing_not_active", "Only active listings can be edited."));
    render(<ListingForm categories={categories} listing={listing()} />);
    expect(screen.getByLabelText("Price in dollars")).toHaveValue("12.50");
    await userEvent.click(screen.getByRole("button", { name: "Save changes" }));
    expect(calls[0]!.method).toBe("PUT");
    expect(await screen.findByRole("alert")).toHaveTextContent("Only active listings can be edited.");
    expect(router.push).not.toHaveBeenCalled();
  });
});

describe("saving from a flyer", () => {
  test("tears the tab at once and tells the server", async () => {
    const calls = mockFetch(() => ({ status: 204 }));
    render(<Flyer listing={listing()} />);
    const save = screen.getByRole("button", { name: "Save Desk lamp" });
    expect(save).toHaveAttribute("aria-pressed", "false");
    await userEvent.click(save);
    expect(save).toHaveAttribute("aria-pressed", "true");
    await userEvent.click(save);
    expect(calls.map((c) => c.method)).toEqual(["PUT", "DELETE"]);
  });

  test("puts the tab back if saving fails", async () => {
    mockFetch(() => problem(500, "internal_error", "Something went wrong on our side."));
    render(<Flyer listing={listing()} />);
    await userEvent.click(screen.getByRole("button", { name: "Save Desk lamp" }));
    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Save Desk lamp" })).toHaveAttribute("aria-pressed", "false");
  });

  test("sends logged-out people to log in", async () => {
    mockFetch(() => problem(401, "unauthenticated", "Log in to continue."));
    render(<Flyer listing={listing()} />);
    await userEvent.click(screen.getByRole("button", { name: "Save Desk lamp" }));
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(expect.stringContaining("/login?next=")));
  });

  test("your own items have nothing to save, and status replaces the seller line", () => {
    const { rerender } = render(<Flyer listing={listing({ mine: true })} />);
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
    expect(screen.getByText("Good condition, from you")).toBeInTheDocument();
    rerender(<Flyer listing={listing({ status: "SOLD" })} />);
    expect(screen.getByText("Sold")).toBeInTheDocument();
  });
});

describe("BuyerActions", () => {
  test("sends an offer in cents and confirms it", async () => {
    const calls = mockFetch(() => ({ status: 201, body: offer({ amountCents: 1100 }) }));
    render(<BuyerActions listing={listing()} />);
    const amount = screen.getByLabelText("Your offer in dollars");
    await userEvent.clear(amount);
    await userEvent.type(amount, "11");
    await userEvent.click(screen.getByRole("button", { name: "Make offer" }));
    expect(calls[0]).toMatchObject({ method: "POST", body: { amountCents: 1100 } });
    expect(await screen.findByRole("status")).toHaveTextContent("Offer of $11 sent to Sam Seller.");
  });

  test("rejects a zero offer locally and shows server conflicts", async () => {
    const calls = mockFetch(() => problem(409, "offer_pending", "You already have a pending offer here."));
    render(<BuyerActions listing={listing({ priceCents: 0 })} />);
    const amount = screen.getByLabelText("Your offer in dollars");
    await userEvent.type(amount, "0");
    await userEvent.click(screen.getByRole("button", { name: "Make offer" }));
    expect(calls).toHaveLength(0);
    await userEvent.type(amount, "5");
    await userEvent.click(screen.getByRole("button", { name: "Make offer" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("already have a pending offer");
  });

  test("opens the conversation", async () => {
    mockFetch(() => ({ status: 201, body: { id: "c9" } }));
    render(<BuyerActions listing={listing()} />);
    await userEvent.click(screen.getByRole("button", { name: "Message Sam Seller" }));
    expect(router.push).toHaveBeenCalledWith("/messages/c9");
  });

  test("reports when messaging fails", async () => {
    global.fetch = jest.fn().mockRejectedValue(new TypeError("offline")) as unknown as typeof fetch;
    render(<BuyerActions listing={listing()} />);
    await userEvent.click(screen.getByRole("button", { name: "Message Sam Seller" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Check your connection");
  });
});

describe("OwnerActions", () => {
  test("asks before taking a listing down", async () => {
    const calls = mockFetch(() => ({ status: 204 }));
    render(<OwnerActions listing={listing({ mine: true })} />);
    await userEvent.click(screen.getByRole("button", { name: "Take down" }));
    expect(calls).toHaveLength(0);
    await userEvent.click(screen.getByRole("button", { name: "Keep it up" }));
    await userEvent.click(screen.getByRole("button", { name: "Take down" }));
    await userEvent.click(screen.getByRole("button", { name: "Take it down" }));
    expect(calls[0]!.method).toBe("DELETE");
    expect(router.push).toHaveBeenCalledWith("/selling");
  });

  test("offers only the moves each status allows", async () => {
    const calls = mockFetch(() => ({ body: listing() }));
    const { rerender } = render(<OwnerActions listing={listing({ status: "RESERVED" })} />);
    expect(screen.queryByRole("link", { name: "Edit listing" })).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Cancel the deal and relist" }));
    expect(calls[0]!.body).toEqual({ status: "ACTIVE" });
    await userEvent.click(screen.getByRole("button", { name: "Mark as sold" }));
    expect(calls[1]!.body).toEqual({ status: "SOLD" });
    rerender(<OwnerActions listing={listing({ status: "SOLD" })} />);
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
    rerender(<OwnerActions listing={listing({ status: "REMOVED" })} />);
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });

  test("shows why a change was refused", async () => {
    mockFetch(() => problem(409, "bad_transition", "A listing cannot go from SOLD to SOLD."));
    render(<OwnerActions listing={listing()} />);
    await userEvent.click(screen.getByRole("button", { name: "Mark as sold" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("cannot go from SOLD");
  });
});

describe("OfferRow", () => {
  test("sellers accept or decline, buyers withdraw, settled offers have no buttons", async () => {
    const calls = mockFetch(() => ({ body: offer() }));
    const { rerender } = render(<OfferRow offer={offer()} box="RECEIVED" />);
    await userEvent.click(screen.getByRole("button", { name: "Accept $10 for Desk lamp" }));
    await userEvent.click(screen.getByRole("button", { name: "Decline $10 for Desk lamp" }));
    expect(screen.queryByRole("button", { name: /Withdraw/ })).not.toBeInTheDocument();
    rerender(<OfferRow offer={offer()} box="SENT" />);
    await userEvent.click(screen.getByRole("button", { name: "Withdraw $10 for Desk lamp" }));
    expect(calls.map((c) => c.url)).toEqual(["accept", "reject", "withdraw"].map((a) => `/api/v1/offers/o1/${a}`));
    rerender(<OfferRow offer={offer({ status: "REJECTED" })} box="SENT" />);
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
    expect(screen.getByText("Declined")).toBeInTheDocument();
  });

  test("explains a lost race and reloads the list", async () => {
    mockFetch(() => problem(409, "offer_not_pending", "This offer was already withdrawn."));
    render(<OfferRow offer={offer()} box="RECEIVED" />);
    await userEvent.click(screen.getByRole("button", { name: /Accept/ }));
    expect(await screen.findByRole("alert")).toHaveTextContent("already withdrawn");
    expect(router.refresh).toHaveBeenCalled();
  });
});

test("Pager links only to pages that exist", () => {
  const href = (p: number) => `/?page=${p}`;
  const { container, rerender } = render(<Pager page={0} totalPages={1} href={href} />);
  expect(container).toBeEmptyDOMElement();
  rerender(<Pager page={0} totalPages={3} href={href} />);
  expect(screen.queryByRole("link", { name: "Previous" })).not.toBeInTheDocument();
  expect(screen.getByRole("link", { name: "Next" })).toHaveAttribute("href", "/?page=1");
  rerender(<Pager page={2} totalPages={3} href={href} />);
  expect(screen.queryByRole("link", { name: "Next" })).not.toBeInTheDocument();
});
