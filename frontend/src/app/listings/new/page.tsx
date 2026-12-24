import type { Metadata } from "next";
import { ListingForm } from "@/components/listing-form";
import { apiGet, requireMe } from "@/lib/server-api";
import type { Category } from "@/lib/types";

export const metadata: Metadata = { title: "Post an item" };

export default async function NewListing() {
  await requireMe("/listings/new");
  const categories = await apiGet<Category[]>("/categories", { public: true });
  return (
    <section className="desk">
      <h1>Post an item</h1>
      <ListingForm categories={categories} />
    </section>
  );
}
