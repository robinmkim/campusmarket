/**
 * The JWT lives in an httpOnly cookie on the web origin: page scripts cannot read it, so an XSS bug cannot copy it
 * out. The cost is that browsers attach cookies by themselves, which is why every write goes through sameOrigin().
 */
export const cookieSecure = () => process.env.COOKIE_SECURE !== "false";

/** The __Host- prefix makes browsers insist on Secure, Path=/ and no Domain. It needs HTTPS (or localhost). */
export const cookieName = () => (cookieSecure() ? "__Host-cm_session" : "cm_session");

export const cookieOptions = (expiresAt: string) =>
  ({ httpOnly: true, sameSite: "lax", secure: cookieSecure(), path: "/", expires: new Date(expiresAt) }) as const;

export const apiUrl = () => process.env.API_URL ?? "http://localhost:8080";

/** CSRF check: browsers always send Origin on cross-site writes, and pages cannot forge it. */
export function sameOrigin(request: Request): boolean {
  const origin = request.headers.get("origin");
  const host = request.headers.get("host");
  if (!origin || !host) return false;
  try {
    return new URL(origin).host === host;
  } catch {
    return false; // "null", sent by sandboxed frames
  }
}

export function problem(status: number, code: string, detail: string): Response {
  return Response.json(
    { status, code, detail },
    { status, headers: { "Content-Type": "application/problem+json", "Cache-Control": "no-store" } },
  );
}
