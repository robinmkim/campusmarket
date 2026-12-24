"use client";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { LocalTime } from "./local-time";
import { api, describe } from "@/lib/client-api";
import { OFFER_STATUS } from "@/lib/labels";
import { formatPrice } from "@/lib/money";
import type { Offer } from "@/lib/types";

export function OfferRow({ offer, box }: { offer: Offer; box: "SENT" | "RECEIVED" }) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();
  const { listing } = offer;

  async function act(action: "accept" | "reject" | "withdraw") {
    setBusy(true);
    setError(undefined);
    try {
      await api.post(`/offers/${offer.id}/${action}`);
    } catch (e) {
      setError(describe(e));
    } finally {
      setBusy(false);
      router.refresh(); // on failure too: the offer has probably changed since the page loaded
    }
  }

  const about = `${formatPrice(offer.amountCents)} for ${listing.title}`;
  return (
    <article className="slip" data-paper={listing.category}>
      <div>
        <h3><Link href={`/listings/${listing.id}`}>{listing.title}</Link></h3>
        <p>
          <strong>{formatPrice(offer.amountCents)}</strong> {box === "SENT" ? "from you to" : "from"}{" "}
          {box === "SENT" ? offer.seller.displayName : offer.buyer.displayName}, asking {formatPrice(listing.priceCents)}
        </p>
        <p className="muted"><LocalTime iso={offer.createdAt} /></p>
      </div>
      <div className="slip-side">
        <p className="offer-status" data-status={offer.status}>{OFFER_STATUS[offer.status]}</p>
        {offer.status === "PENDING" && (
          <div className="slip-actions">
            {box === "RECEIVED" ? (
              <>
                <button type="button" className="button primary" disabled={busy} aria-label={`Accept ${about}`}
                  onClick={() => act("accept")}>Accept</button>
                <button type="button" className="button" disabled={busy} aria-label={`Decline ${about}`}
                  onClick={() => act("reject")}>Decline</button>
              </>
            ) : (
              <button type="button" className="button" disabled={busy} aria-label={`Withdraw ${about}`}
                onClick={() => act("withdraw")}>Withdraw</button>
            )}
          </div>
        )}
        {error && <p role="alert" className="field-error">{error}</p>}
      </div>
    </article>
  );
}
