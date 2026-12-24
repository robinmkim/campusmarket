"use client";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { api, describe, isLoggedOut } from "@/lib/client-api";
import { formatPrice } from "@/lib/money";

type Props = { id: string; title: string; priceCents: number; saved: boolean; canSave: boolean };

/** The fringe of tear-off tabs under a flyer. Saving an item tears off the last one. */
export function TearStrip({ id, title, priceCents, saved: initial, canSave }: Props) {
  const router = useRouter();
  const [saved, setSaved] = useState(initial);
  const [error, setError] = useState<string>();
  const price = formatPrice(priceCents);
  const tabs = Array.from({ length: 5 }, (_, i) => <span key={i} className="tab">{price}</span>);

  if (!canSave) {
    return <div className="tabs" aria-hidden="true">{tabs}<span className="tab">{price}</span></div>;
  }

  async function toggle() {
    const next = !saved;
    setSaved(next); // show it at once, undo if the server says no
    setError(undefined);
    try {
      await (next ? api.put(`/listings/${id}/favorite`) : api.delete(`/listings/${id}/favorite`));
      router.refresh();
    } catch (e) {
      setSaved(!next);
      if (isLoggedOut(e)) router.push(`/login?next=${encodeURIComponent(`/listings/${id}`)}`);
      else setError(describe(e));
    }
  }

  return (
    <>
      <div className="tabs">
        <span className="tabs-plain" aria-hidden="true">{tabs}</span>
        <button type="button" className="tab-save" data-torn={saved} aria-pressed={saved}
          aria-label={`Save ${title}`} onClick={toggle}>
          <span className="tab tab-tear" aria-hidden="true">Save</span>
          <span className="tab-gap" aria-hidden="true">Saved</span>
        </button>
      </div>
      {error && <p role="alert" className="on-board-error">{error}</p>}
    </>
  );
}
