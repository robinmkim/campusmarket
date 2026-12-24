"use client";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Field } from "./field";
import { api, describe } from "@/lib/client-api";
import { CONDITIONS } from "@/lib/labels";
import { centsToInput, parseDollars } from "@/lib/money";
import { ApiError } from "@/lib/problem";
import type { Category, Listing } from "@/lib/types";

export function ListingForm({ categories, listing }: { categories: Category[]; listing?: Listing }) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();
  const [errors, setErrors] = useState<Record<string, string>>({});

  async function submit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const priceCents = parseDollars(String(form.get("price")));
    setError(undefined);
    if (priceCents === null) {
      setErrors({ priceCents: "Enter a price like 25 or 12.50. Use 0 to give it away." });
      return;
    }
    setErrors({});
    setBusy(true);
    const body = {
      title: form.get("title"),
      description: form.get("description"),
      category: form.get("category"),
      condition: form.get("condition") || null,
      priceCents,
    };
    try {
      const saved = listing
        ? await api.put<Listing>(`/listings/${listing.id}`, body)
        : await api.post<Listing>("/listings", body);
      router.push(`/listings/${saved.id}`);
      router.refresh();
    } catch (e) {
      setErrors(e instanceof ApiError ? e.problem.errors : {});
      setError(describe(e));
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} className="stack" noValidate>
      {error && <p role="alert" className="notice-error">{error}</p>}
      <Field label="Title" name="title" error={errors.title}>
        {(p) => <input {...p} maxLength={100} defaultValue={listing?.title} required />}
      </Field>
      <Field label="Description" name="description" error={errors.description}
        hint="Say what is wrong with it too. It saves everyone a trip.">
        {(p) => <textarea {...p} rows={5} maxLength={2000} defaultValue={listing?.description} required />}
      </Field>
      <div className="row">
        <Field label="Category" name="category" error={errors.category}>
          {(p) => (
            <select {...p} defaultValue={listing?.category.slug ?? ""} required>
              <option value="" disabled>Choose one</option>
              {categories.map((c) => <option key={c.slug} value={c.slug}>{c.name}</option>)}
            </select>
          )}
        </Field>
        <Field label="Condition" name="condition" error={errors.condition}>
          {(p) => (
            <select {...p} defaultValue={listing?.condition ?? ""} required>
              <option value="" disabled>Choose one</option>
              {Object.entries(CONDITIONS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          )}
        </Field>
        <Field label="Price in dollars" name="price" error={errors.priceCents}>
          {(p) => <input {...p} inputMode="decimal" required
            defaultValue={listing ? centsToInput(listing.priceCents) : undefined} />}
        </Field>
      </div>
      <button className="button primary" disabled={busy}>
        {listing ? (busy ? "Saving" : "Save changes") : busy ? "Posting" : "Post listing"}
      </button>
    </form>
  );
}
