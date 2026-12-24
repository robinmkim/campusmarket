import "server-only";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { cache } from "react";
import { toApiError } from "./problem";
import { apiUrl, cookieName } from "./session";
import type { Me } from "./types";

const request = (path: string, token?: string) =>
  fetch(`${apiUrl()}/api/v1${path}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
    cache: "no-store", // responses depend on who is asking
    signal: AbortSignal.timeout(8000),
  });

/** Reads from the API while rendering on the server. */
export async function apiGet<T>(path: string, options: { public?: boolean } = {}): Promise<T> {
  const token = (await cookies()).get(cookieName())?.value;
  let response = await request(path, token);
  if (response.status === 401 && token && options.public) {
    response = await request(path); // a stale login should not hide public pages
  }
  if (!response.ok) throw await toApiError(response);
  return (await response.json()) as T;
}

/** The logged-in person, or null. Cached per request, so the header and the page share one call. */
export const getMe = cache(async (): Promise<Me | null> => {
  const token = (await cookies()).get(cookieName())?.value;
  if (!token) return null;
  const response = await request("/me", token);
  if (response.status === 401 || response.status === 404) return null;
  if (!response.ok) throw await toApiError(response);
  return (await response.json()) as Me;
});

export async function requireMe(returnTo: string): Promise<Me> {
  return (await getMe()) ?? redirect(`/login?next=${encodeURIComponent(returnTo)}`);
}
