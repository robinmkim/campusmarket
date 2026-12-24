"use client";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { api, describe } from "@/lib/client-api";
import type { Listing } from "@/lib/types";

/** What a seller can do with their own listing. Only moves the API allows from the current status are shown. */
export function OwnerActions({ listing }: { listing: Listing }) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();
  const [confirming, setConfirming] = useState(false);
  const { status } = listing;

  async function run(action: () => Promise<unknown>, after?: string) {
    setBusy(true);
    setError(undefined);
    try {
      await action();
      if (after) router.push(after);
      router.refresh();
    } catch (e) {
      setError(describe(e));
    } finally {
      setBusy(false);
    }
  }
  const setStatus = (next: "SOLD" | "ACTIVE") => run(() => api.patch(`/listings/${listing.id}/status`, { status: next }));

  if (status === "SOLD") return <p>You sold this. It stays here as a record.</p>;
  if (status === "REMOVED") return <p>You took this down. Nobody else can see it.</p>;

  return (
    <div className="stack">
      {error && <p role="alert" className="notice-error">{error}</p>}
      {status === "RESERVED" && <p>You accepted an offer. Mark it sold once it has changed hands.</p>}
      <Link className="button" href="/offers">See offers</Link>
      <button type="button" className="button primary" disabled={busy} onClick={() => setStatus("SOLD")}>Mark as sold</button>
      {status === "ACTIVE" && <Link className="button" href={`/listings/${listing.id}/edit`}>Edit listing</Link>}
      {status === "RESERVED" && (
        <button type="button" className="button" disabled={busy} onClick={() => setStatus("ACTIVE")}>
          Cancel the deal and relist
        </button>
      )}
      {confirming ? (
        <div className="confirm" role="group" aria-label="Confirm taking it down">
          <p>Take this down? Open offers will be declined, and you cannot put it back.</p>
          <button type="button" className="button danger" disabled={busy}
            onClick={() => run(() => api.delete(`/listings/${listing.id}`), "/selling")}>Take it down</button>
          <button type="button" className="button" onClick={() => setConfirming(false)}>Keep it up</button>
        </div>
      ) : (
        <button type="button" className="button" onClick={() => setConfirming(true)}>Take down</button>
      )}
    </div>
  );
}
