import type { Metadata } from "next";
import { notFound, redirect } from "next/navigation";
import { getListing } from "../get-listing";
import { ListingForm } from "@/components/listing-form";
import { apiGet, requireMe } from "@/lib/server-api";
import type { Category } from "@/lib/types";

export const metadata: Metadata = { title: "Edit listing" };

export default async function EditListing({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  await requireMe(`/listings/${id}/edit`);
  const [listing, categories] = await Promise.all([
    getListing(id),
    apiGet<Category[]>("/categories", { public: true }),
  ]);
  // Convenience only. The API makes the same checks, and those are the ones that count.
  if (!listing.mine) notFound();
  if (listing.status !== "ACTIVE") redirect(`/listings/${id}`);
  return (
    <section className="desk">
      <h1>Edit listing</h1>
      <ListingForm categories={categories} listing={listing} />
    </section>
  );
}
