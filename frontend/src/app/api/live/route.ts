import { cookies } from "next/headers";
import { apiUrl, cookieName, problem, sameOrigin } from "@/lib/session";

/** Exchanges the login cookie for a single-use WebSocket ticket, and says where to connect. */
export async function POST(request: Request) {
  if (!sameOrigin(request)) return problem(403, "cross_site", "This request did not come from CampusMarket.");
  const token = (await cookies()).get(cookieName())?.value;
  if (!token) return problem(401, "unauthenticated", "Log in to continue.");
  try {
    const upstream = await fetch(`${apiUrl()}/api/v1/ws-tickets`, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}` },
      cache: "no-store",
      signal: AbortSignal.timeout(8000),
    });
    if (!upstream.ok) return problem(upstream.status, "ticket_refused", "Log in to continue.");
    const { ticket } = (await upstream.json()) as { ticket: string };
    // Read at run time, unlike NEXT_PUBLIC_ variables, so one image works in every environment.
    const url = process.env.WS_PUBLIC_URL ?? "ws://localhost:8080/ws";
    return Response.json({ url, ticket }, { headers: { "Cache-Control": "no-store" } });
  } catch {
    return problem(502, "api_unreachable", "CampusMarket is not responding. Try again in a moment.");
  }
}
