import Link from "next/link";
import { CategoryArt } from "./category-art";
import { TearStrip } from "./tear-strip";
import { CONDITIONS, LISTING_STATUS } from "@/lib/labels";
import { formatPrice } from "@/lib/money";
import type { Listing } from "@/lib/types";

export function Flyer({ listing }: { listing: Listing }) {
  return (
    <article className="flyer">
      <div className="sheet" data-paper={listing.category.slug}>
        <CategoryArt category={listing.category.slug} />
        <h2 className="flyer-title">
          <Link href={`/listings/${listing.id}`}>{listing.title}</Link>
        </h2>
        <p className="price">{formatPrice(listing.priceCents)}</p>
        <p className="flyer-facts">
          {listing.status === "ACTIVE"
            ? `${CONDITIONS[listing.condition]} condition, from ${listing.mine ? "you" : listing.seller.displayName}`
            : LISTING_STATUS[listing.status]}
        </p>
      </div>
      {/* Remount when the server's answer changes, so the strip never shows a stale state. */}
      <TearStrip key={String(listing.favorite)} id={listing.id} title={listing.title} priceCents={listing.priceCents}
        saved={listing.favorite} canSave={!listing.mine} />
    </article>
  );
}

export function FlyerGrid({ listings }: { listings: Listing[] }) {
  return (
    <ul className="flyers">
      {listings.map((l) => <li key={l.id}><Flyer listing={l} /></li>)}
    </ul>
  );
}
