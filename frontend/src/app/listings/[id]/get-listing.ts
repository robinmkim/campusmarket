import { notFound } from "next/navigation";
import { cache } from "react";
import { ApiError } from "@/lib/problem";
import { apiGet } from "@/lib/server-api";
import type { Listing } from "@/lib/types";

/** Shared by the page and its metadata, which render in the same request. */
export const getListing = cache(async (id: string): Promise<Listing> => {
  try {
    return await apiGet<Listing>(`/listings/${encodeURIComponent(id)}`, { public: true });
  } catch (e) {
    if (e instanceof ApiError && [400, 404].includes(e.problem.status)) notFound();
    throw e;
  }
});
