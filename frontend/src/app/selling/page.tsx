import type { Metadata } from "next";
import Link from "next/link";
import { FlyerGrid } from "@/components/flyer";
import { Pager } from "@/components/pager";
import { apiGet, requireMe } from "@/lib/server-api";
import type { Listing, Page } from "@/lib/types";

export const metadata: Metadata = { title: "Your listings" };

export default async function SellingPage({ searchParams }: { searchParams: Promise<{ page?: string }> }) {
  await requireMe("/selling");
  const page = Math.min(Math.max(Number.parseInt((await searchParams).page ?? "0", 10) || 0, 0), 1000);
  const results = await apiGet<Page<Listing>>(`/me/listings?page=${page}`);
  return (
    <section className="board">
      <h1 className="board-title">Your listings</h1>
      {results.items.length === 0 ? (
        <div className="blank">
          <h2>You are not selling anything</h2>
          <p>Post something you no longer need.</p>
          <Link className="button" href="/listings/new">Post an item</Link>
        </div>
      ) : (
        <>
          <FlyerGrid listings={results.items} />
          <Pager page={results.page} totalPages={results.totalPages} href={(p) => `/selling?page=${p}`} />
        </>
      )}
    </section>
  );
}
