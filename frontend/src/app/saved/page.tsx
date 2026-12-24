import type { Metadata } from "next";
import Link from "next/link";
import { FlyerGrid } from "@/components/flyer";
import { Pager } from "@/components/pager";
import { apiGet, requireMe } from "@/lib/server-api";
import type { Listing, Page } from "@/lib/types";

export const metadata: Metadata = { title: "Saved items" };

export default async function SavedPage({ searchParams }: { searchParams: Promise<{ page?: string }> }) {
  await requireMe("/saved");
  const page = Math.min(Math.max(Number.parseInt((await searchParams).page ?? "0", 10) || 0, 0), 1000);
  const results = await apiGet<Page<Listing>>(`/me/favorites?page=${page}`);
  return (
    <section className="board">
      <h1 className="board-title">Saved items</h1>
      {results.items.length === 0 ? (
        <div className="blank">
          <h2>No saved items</h2>
          <p>Tear the Save tab off any flyer and it will show up here.</p>
          <Link className="button" href="/">See what is for sale</Link>
        </div>
      ) : (
        <>
          <FlyerGrid listings={results.items} />
          <Pager page={results.page} totalPages={results.totalPages} href={(p) => `/saved?page=${p}`} />
        </>
      )}
    </section>
  );
}
