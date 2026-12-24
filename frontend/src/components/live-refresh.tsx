"use client";
import { useRouter } from "next/navigation";
import { useLive } from "@/lib/use-live";
import type { LiveEvent } from "@/lib/types";

/** Reloads a server-rendered page when something it shows changes, and after any gap in the connection. */
export function LiveRefresh({ on }: { on: Exclude<LiveEvent["type"], "ready">[] }) {
  const router = useRouter();
  useLive((event) => { if (event.type !== "ready" && on.includes(event.type)) router.refresh(); }, () => router.refresh());
  return null;
}
