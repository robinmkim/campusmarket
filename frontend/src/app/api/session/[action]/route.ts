import { cookies } from "next/headers";
import { apiUrl, cookieName, cookieOptions, problem, sameOrigin } from "@/lib/session";

/** Login, signup and logout. The API's token goes into the cookie and is never included in the response. */
export async function POST(request: Request, { params }: { params: Promise<{ action: string }> }) {
  if (!sameOrigin(request)) return problem(403, "cross_site", "This request did not come from CampusMarket.");
  const { action } = await params;
  const jar = await cookies();

  if (action === "logout") {
    jar.set(cookieName(), "", { ...cookieOptions(new Date(0).toISOString()) });
    return new Response(null, { status: 204 });
  }
  if (action !== "login" && action !== "signup") return problem(404, "not_found", "Not found.");

  let upstream: Response;
  try {
    upstream = await fetch(`${apiUrl()}/api/v1/auth/${action}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: await request.text(),
      cache: "no-store",
      signal: AbortSignal.timeout(8000),
    });
  } catch {
    return problem(502, "api_unreachable", "CampusMarket is not responding. Try again in a moment.");
  }
  if (!upstream.ok) {
    return new Response(await upstream.text(), {
      status: upstream.status,
      headers: { "Content-Type": "application/problem+json", "Cache-Control": "no-store" },
    });
  }
  const { accessToken, expiresAt, user } = (await upstream.json()) as {
    accessToken: string;
    expiresAt: string;
    user: unknown;
  };
  jar.set(cookieName(), accessToken, cookieOptions(expiresAt));
  return Response.json({ user }, { headers: { "Cache-Control": "no-store" } });
}
