import { cookies } from "next/headers";
import { apiUrl, cookieName, problem, sameOrigin } from "@/lib/session";

const MAX_BODY = 64 * 1024;

/** Forwards browser calls to the API, swapping the httpOnly cookie for a bearer token on the way. */
async function forward(request: Request, { params }: { params: Promise<{ path: string[] }> }) {
  const { path } = await params;
  // Plain segments only, so nothing here can climb out of /api/v1. Login has its own route, which hides the token.
  if (path[0] === "auth" || !path.every((segment) => /^[A-Za-z0-9-]+$/.test(segment))) {
    return problem(404, "not_found", "Not found.");
  }
  const write = request.method !== "GET";
  if (write && !sameOrigin(request)) {
    return problem(403, "cross_site", "This request did not come from CampusMarket.");
  }
  const body = write ? await request.text() : undefined;
  if (body && body.length > MAX_BODY) return problem(413, "too_large", "That is too much text to send at once.");

  const headers = new Headers();
  const token = (await cookies()).get(cookieName())?.value;
  if (token) headers.set("Authorization", `Bearer ${token}`);
  if (body) headers.set("Content-Type", "application/json");

  try {
    const upstream = await fetch(`${apiUrl()}/api/v1/${path.join("/")}${new URL(request.url).search}`, {
      method: request.method,
      headers,
      body: body || undefined,
      cache: "no-store",
      redirect: "manual",
      signal: AbortSignal.timeout(8000),
    });
    // Copy only what the browser needs rather than passing every upstream header through.
    return new Response(upstream.status === 204 ? null : await upstream.arrayBuffer(), {
      status: upstream.status,
      headers: {
        "Content-Type": upstream.headers.get("content-type") ?? "application/json",
        "Cache-Control": "no-store",
      },
    });
  } catch {
    return problem(502, "api_unreachable", "CampusMarket is not responding. Try again in a moment.");
  }
}

export { forward as GET, forward as POST, forward as PUT, forward as PATCH, forward as DELETE };
