import type { Metadata } from "next";
import { LiveRefresh } from "@/components/live-refresh";
import { OfferRow } from "@/components/offer-row";
import { apiGet, requireMe } from "@/lib/server-api";
import type { Offer, Page } from "@/lib/types";

export const metadata: Metadata = { title: "Offers" };

export default async function OffersPage() {
  await requireMe("/offers");
  const [received, sent] = await Promise.all([
    apiGet<Page<Offer>>("/me/offers?box=RECEIVED"),
    apiGet<Page<Offer>>("/me/offers?box=SENT"),
  ]);
  const list = (title: string, page: Page<Offer>, box: "RECEIVED" | "SENT", empty: string) => (
    <section aria-labelledby={`offers-${box}`}>
      <h2 id={`offers-${box}`}>{title}</h2>
      {page.items.length === 0 ? <p className="muted">{empty}</p> : (
        <ul className="slips">{page.items.map((o) => <li key={o.id}><OfferRow offer={o} box={box} /></li>)}</ul>
      )}
      {page.totalItems > page.items.length && <p className="muted">Showing the newest {page.items.length} of {page.totalItems}.</p>}
    </section>
  );
  return (
    <div className="desk wide-desk">
      <LiveRefresh on={["offer.changed"]} />
      <h1>Offers</h1>
      <p>Accepting an offer reserves the item and declines the others.</p>
      {list("On your listings", received, "RECEIVED", "No offers yet. They appear here as soon as someone makes one.")}
      {list("Sent by you", sent, "SENT", "You have not made any offers.")}
    </div>
  );
}
