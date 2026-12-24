"use client";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Field } from "./field";
import { api, describe } from "@/lib/client-api";
import { centsToInput, formatPrice, parseDollars } from "@/lib/money";
import type { Conversation, Listing, Offer } from "@/lib/types";

/** What a buyer can do from a flyer: make an offer or write to the seller. */
export function BuyerActions({ listing }: { listing: Listing }) {
  const router = useRouter();
  const [busy, setBusy] = useState<"offer" | "message">();
  const [error, setError] = useState<string>();
  const [amountError, setAmountError] = useState<string>();
  const [sent, setSent] = useState<Offer>();

  async function makeOffer(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(undefined);
    const amountCents = parseDollars(String(new FormData(event.currentTarget).get("amount")));
    if (!amountCents) {
      setAmountError("Enter an amount like 25 or 12.50.");
      return;
    }
    setAmountError(undefined);
    setBusy("offer");
    try {
      setSent(await api.post<Offer>(`/listings/${listing.id}/offers`, { amountCents }));
    } catch (e) {
      setError(describe(e));
    } finally {
      setBusy(undefined);
    }
  }

  async function message() {
    setError(undefined);
    setBusy("message");
    try {
      const conversation = await api.post<Conversation>(`/listings/${listing.id}/conversation`);
      router.push(`/messages/${conversation.id}`);
    } catch (e) {
      setError(describe(e));
      setBusy(undefined);
    }
  }

  return (
    <div className="stack">
      {error && <p role="alert" className="notice-error">{error}</p>}
      {sent ? (
        <p role="status" className="notice">
          Offer of {formatPrice(sent.amountCents)} sent to {listing.seller.displayName}.{" "}
          <Link href="/offers">See your offers</Link>
        </p>
      ) : (
        <form onSubmit={makeOffer} className="stack" noValidate>
          <Field label="Your offer in dollars" name="amount" error={amountError}>
            {(p) => <input {...p} inputMode="decimal"
              defaultValue={listing.priceCents ? centsToInput(listing.priceCents) : ""} />}
          </Field>
          <button className="button primary" disabled={!!busy}>{busy === "offer" ? "Sending offer" : "Make offer"}</button>
        </form>
      )}
      <button type="button" className="button" onClick={message} disabled={!!busy}>
        Message {listing.seller.displayName}
      </button>
    </div>
  );
}
