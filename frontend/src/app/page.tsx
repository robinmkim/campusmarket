import Link from "next/link";
import { FlyerGrid } from "@/components/flyer";
import { Pager } from "@/components/pager";
import { CONDITIONS } from "@/lib/labels";
import { parseDollars } from "@/lib/money";
import { ApiError } from "@/lib/problem";
import { apiGet } from "@/lib/server-api";
import type { Category, Listing, Page } from "@/lib/types";

type Search = Record<string, string | string[] | undefined>;
const one = (v: string | string[] | undefined) => (Array.isArray(v) ? v[0] : v) ?? "";

/** The page URL holds the whole search, so results can be linked, reloaded and used without JavaScript. */
export default async function Browse({ searchParams }: { searchParams: Promise<Search> }) {
  const raw = await searchParams;
  const s = {
    q: one(raw.q).slice(0, 100),
    category: one(raw.category),
    condition: one(raw.condition),
    max: one(raw.max),
    sort: one(raw.sort),
    page: one(raw.page),
  };
  const url = (change: Partial<typeof s>) => {
    const params = new URLSearchParams(Object.entries({ ...s, page: "", ...change }).filter(([, v]) => v));
    return params.size ? `/?${params}` : "/";
  };

  const query = new URLSearchParams();
  if (s.q) query.set("q", s.q);
  if (s.category) query.set("category", s.category);
  if (s.condition) query.set("condition", s.condition);
  if (s.sort) query.set("sort", s.sort);
  if (s.page) query.set("page", s.page);
  const max = s.max ? parseDollars(s.max) : null;
  if (max !== null) query.set("maxPriceCents", String(max));

  const [categories, results] = await Promise.all([
    apiGet<Category[]>("/categories", { public: true }),
    apiGet<Page<Listing>>(`/listings?${query}`, { public: true }).catch((e: unknown) => {
      if (e instanceof ApiError && e.problem.status === 400) return null; // a hand-edited URL
      throw e;
    }),
  ]);
  const badMax = s.max !== "" && max === null;
  const filtered = Boolean(s.q || s.category || s.condition || s.max);

  return (
    <>
      <h1 className="sr-only">Items for sale</h1>
      <section className="finder" aria-label="Find an item">
        <form action="/" role="search">
          <div className="field grow">
            <label htmlFor="q">Search</label>
            <input id="q" name="q" type="search" defaultValue={s.q} maxLength={100} placeholder="Desk lamp, calculus, bike lock" />
          </div>
          {s.category && <input type="hidden" name="category" value={s.category} />}
          <div className="field">
            <label htmlFor="condition">Condition</label>
            <select id="condition" name="condition" defaultValue={s.condition}>
              <option value="">Any</option>
              {Object.entries(CONDITIONS).map(([v, label]) => <option key={v} value={v}>{label}</option>)}
            </select>
          </div>
          <div className="field narrow">
            <label htmlFor="max">Most you will pay</label>
            <input id="max" name="max" inputMode="decimal" defaultValue={s.max} placeholder="$"
              aria-invalid={badMax || undefined} aria-describedby={badMax ? "max-error" : undefined} />
          </div>
          <div className="field">
            <label htmlFor="sort">Sort by</label>
            <select id="sort" name="sort" defaultValue={s.sort || "NEWEST"}>
              <option value="NEWEST">Newest</option>
              <option value="PRICE_ASC">Lowest price</option>
              <option value="PRICE_DESC">Highest price</option>
            </select>
          </div>
          <button className="button primary">Search</button>
        </form>
        {badMax && <p id="max-error" className="field-error">Ignoring the price limit. Enter it like 25 or 12.50.</p>}
        <nav className="papers" aria-label="Categories">
          <Link href={url({ category: "" })} aria-current={!s.category ? "true" : undefined}>Everything</Link>
          {categories.map((c) => (
            <Link key={c.slug} href={url({ category: c.slug })} data-paper={c.slug}
              aria-current={s.category === c.slug ? "true" : undefined}>{c.name}</Link>
          ))}
        </nav>
      </section>
      <section className="board" aria-label="Results">
        {results === null ? (
          <div className="blank">
            <h2>That search does not work</h2>
            <p>One of the filters in the address is not valid.</p>
            <Link className="button" href="/">Show everything</Link>
          </div>
        ) : results.items.length === 0 ? (
          <div className="blank">
            <h2>{filtered ? "Nothing matches" : "The board is empty"}</h2>
            <p>{filtered ? "Try fewer words or another category." : "Post the first item."}</p>
            <Link className="button" href={filtered ? "/" : "/listings/new"}>{filtered ? "Show everything" : "Post an item"}</Link>
          </div>
        ) : (
          <>
            <p className="count">{results.totalItems} {results.totalItems === 1 ? "item" : "items"}</p>
            <FlyerGrid listings={results.items} />
            <Pager page={results.page} totalPages={results.totalPages} href={(p) => url({ page: p ? String(p) : "" })} />
          </>
        )}
      </section>
    </>
  );
}
