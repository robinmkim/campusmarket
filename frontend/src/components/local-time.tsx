"use client";
import { useSyncExternalStore } from "react";

const never = () => () => {};
const format = (iso: string, timeZone?: string) =>
  new Date(iso).toLocaleString("en-US", { month: "short", day: "numeric", hour: "numeric", minute: "2-digit", timeZone });

/** The server does not know the reader's time zone, so it renders UTC and the browser corrects it. */
export function LocalTime({ iso }: { iso: string }) {
  const text = useSyncExternalStore(never, () => format(iso), () => format(iso, "UTC"));
  return <time dateTime={iso}>{text}</time>;
}
