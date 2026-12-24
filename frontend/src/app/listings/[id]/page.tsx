import type { Metadata } from "next";
import Link from "next/link";
import { BuyerActions } from "@/components/buyer-actions";
import { CategoryArt } from "@/components/category-art";
import { LocalTime } from "@/components/local-time";
import { OwnerActions } from "@/components/owner-actions";
import { TearStrip } from "@/components/tear-strip";
import { CONDITIONS, LISTING_STATUS } from "@/lib/labels";
import { formatPrice } from "@/lib/money";
import { getMe } from "@/lib/server-api";
import { getListing } from "./get-listing";

type Props = { params: Promise<{ id: string }> };

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  return { title: (await getListing((await params).id)).title };
}

export default async function ListingPage({ params }: Props) {
  const [listing, me] = await Promise.all([params.then((p) => getListing(p.id)), getMe()]);
  return (
    <section className="board">
      <div className="detail">
        <article className="flyer flyer-large">
          <div className="sheet" data-paper={listing.category.slug}>
            <CategoryArt category={listing.category.slug} />
            <h1 className="flyer-title">{listing.title}</h1>
            <p className="price">{formatPrice(listing.priceCents)}</p>
            <p className="description">{listing.description}</p>
            <dl className="facts">
              <div><dt>Condition</dt><dd>{CONDITIONS[listing.condition]}</dd></div>
              <div><dt>Status</dt><dd>{LISTING_STATUS[listing.status]}</dd></div>
              <div><dt>Seller</dt><dd>{listing.mine ? "You" : listing.seller.displayName}</dd></div>
              <div><dt>Posted</dt><dd><LocalTime iso={listing.createdAt} /></dd></div>
            </dl>
          </div>
          <TearStrip key={String(listing.favorite)} id={listing.id} title={listing.title} priceCents={listing.priceCents}
            saved={listing.favorite} canSave={!listing.mine} />
        </article>
        <aside className="slip-panel" aria-label="What you can do">
          {listing.mine ? (
            <><h2>Your listing</h2><OwnerActions listing={listing} /></>
          ) : listing.status !== "ACTIVE" ? (
            <><h2>{LISTING_STATUS[listing.status]}</h2>
              <p>This item is not taking new offers.</p>
              <Link className="button" href={`/?category=${listing.category.slug}`}>
                See other {listing.category.name.toLowerCase()}
              </Link></>
          ) : me ? (
            <><h2>Interested?</h2><BuyerActions listing={listing} /></>
          ) : (
            <><h2>Interested?</h2>
              <p>Log in to make an offer or message the seller.</p>
              <Link className="button primary" href={`/login?next=/listings/${listing.id}`}>Log in</Link></>
          )}
        </aside>
      </div>
    </section>
  );
}
