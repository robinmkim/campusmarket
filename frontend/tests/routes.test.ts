/** @jest-environment node */
import { POST as live } from "@/app/api/live/route";
import { POST as sessionRoute } from "@/app/api/session/[action]/route";
import { DELETE, GET, POST } from "@/app/api/v1/[...path]/route";
import { proxy } from "@/proxy";
import { NextRequest } from "next/server";

const jar = { get: jest.fn(), set: jest.fn() };
jest.mock("next/headers", () => ({ cookies: async () => jar }));

const upstream = jest.fn();
const SITE = { host: "market.test", origin: "http://market.test" };
const request = (method: string, url = "/", headers: Record<string, string> = SITE, body?: string) =>
  new Request(`http://market.test${url}`, { method, headers, body });
const at = (path: string) => ({ params: Promise.resolve({ path: path.split("/") }) });
const action = (name: string) => ({ params: Promise.resolve({ action: name }) });

beforeEach(() => {
  jest.resetAllMocks();
  process.env.API_URL = "http://api.test";
  process.env.COOKIE_SECURE = "true";
  jar.get.mockReturnValue({ value: "the-token" });
  global.fetch = upstream as unknown as typeof fetch;
  upstream.mockResolvedValue(Response.json({ ok: true }));
});

describe("the /api/v1 route", () => {
  test("swaps the cookie for a bearer token and keeps the query", async () => {
    const res = await GET(request("GET", "/api/v1/listings?q=a%20b"), at("listings"));
    expect(await res.json()).toEqual({ ok: true });
    const [url, init] = upstream.mock.calls[0];
    expect(url).toBe("http://api.test/api/v1/listings?q=a%20b");
    expect(init.headers.get("Authorization")).toBe("Bearer the-token");
  });

  test("passes errors and empty responses through", async () => {
    upstream.mockResolvedValueOnce(Response.json({ code: "forbidden" }, { status: 403 }));
    expect((await POST(request("POST"), at("offers/x/accept"))).status).toBe(403);
    upstream.mockResolvedValueOnce(new Response(null, { status: 204 }));
    expect((await DELETE(request("DELETE"), at("listings/x"))).status).toBe(204);
  });

  test("drops upstream cookies and other headers", async () => {
    upstream.mockResolvedValueOnce(Response.json({}, { headers: { "Set-Cookie": "a=b", "X-Internal": "1" } }));
    const res = await GET(request("GET"), at("listings"));
    expect(res.headers.get("set-cookie")).toBeNull();
    expect(res.headers.get("x-internal")).toBeNull();
  });

  test.each([
    ["another site", { host: "market.test", origin: "http://evil.test" }],
    ["a sandboxed frame", { host: "market.test", origin: "null" }],
    ["no origin at all", { host: "market.test" }],
    ["another port", { host: "market.test", origin: "http://market.test:99" }],
  ])("refuses writes from %s", async (_, headers) => {
    const res = await POST(request("POST", "/", headers as Record<string, string>), at("listings"));
    expect(res.status).toBe(403);
    expect(upstream).not.toHaveBeenCalled();
  });

  test.each(["auth/login", "auth/signup", "../actuator/health", "listings/%2e%2e", "listings/a.b", ""])(
    "does not forward %j", async (path) => {
      expect((await GET(request("GET"), at(path))).status).toBe(404);
      expect(upstream).not.toHaveBeenCalled();
    });

  test("limits body size and reports an unreachable API", async () => {
    expect((await POST(request("POST", "/", SITE, "x".repeat(70_000)), at("listings"))).status).toBe(413);
    upstream.mockRejectedValueOnce(new TypeError("refused"));
    const res = await GET(request("GET"), at("listings"));
    expect(res.status).toBe(502);
    expect((await res.json()).code).toBe("api_unreachable");
  });
});

describe("the session route", () => {
  const good = { accessToken: "secret-jwt", expiresAt: "2030-01-01T00:00:00Z", user: { displayName: "Rowan" } };

  test("puts the token in a locked-down cookie and never in the response", async () => {
    upstream.mockResolvedValueOnce(Response.json(good));
    const res = await sessionRoute(request("POST", "/", SITE, "{}"), action("login"));
    expect(await res.text()).not.toContain("secret-jwt");
    expect(jar.set).toHaveBeenCalledWith("__Host-cm_session", "secret-jwt",
      { httpOnly: true, sameSite: "lax", secure: true, path: "/", expires: new Date(good.expiresAt) });
  });

  test("a failed login sets no cookie", async () => {
    upstream.mockResolvedValueOnce(Response.json({ code: "bad_credentials" }, { status: 401 }));
    const res = await sessionRoute(request("POST", "/", SITE, "{}"), action("login"));
    expect(res.status).toBe(401);
    expect(jar.set).not.toHaveBeenCalled();
  });

  test("logout expires the cookie", async () => {
    expect((await sessionRoute(request("POST"), action("logout"))).status).toBe(204);
    expect(jar.set.mock.calls[0][2].expires.getTime()).toBe(0);
  });

  test("refuses cross-site calls, unknown actions and a dead API", async () => {
    const evil = { host: "market.test", origin: "http://evil.test" };
    expect((await sessionRoute(request("POST", "/", evil), action("login"))).status).toBe(403);
    expect((await sessionRoute(request("POST"), action("admin"))).status).toBe(404);
    upstream.mockRejectedValueOnce(new TypeError("refused"));
    expect((await sessionRoute(request("POST", "/", SITE, "{}"), action("signup"))).status).toBe(502);
  });
});

describe("the live route", () => {
  test("returns a ticket and where to use it, not the token", async () => {
    process.env.WS_PUBLIC_URL = "wss://api.market.test/ws";
    upstream.mockResolvedValueOnce(Response.json({ ticket: "t1" }, { status: 201 }));
    expect(await (await live(request("POST"))).json()).toEqual({ url: "wss://api.market.test/ws", ticket: "t1" });
  });
  test("needs a login, the same origin and a working API", async () => {
    expect((await live(request("POST", "/", { host: "a", origin: "http://b" }))).status).toBe(403);
    upstream.mockResolvedValueOnce(new Response(null, { status: 401 }));
    expect((await live(request("POST"))).status).toBe(401);
    upstream.mockRejectedValueOnce(new TypeError("refused"));
    expect((await live(request("POST"))).status).toBe(502);
    jar.get.mockReturnValue(undefined);
    expect((await live(request("POST"))).status).toBe(401);
  });
});

test("the content security policy has a new nonce each time and allows only our WebSocket host", () => {
  process.env.WS_PUBLIC_URL = "wss://api.market.test/ws";
  const policy = () => proxy(new NextRequest("http://market.test/")).headers.get("content-security-policy")!;
  const [a, b] = [policy(), policy()];
  expect(a).toMatch(/script-src 'self' 'nonce-[^']+' 'strict-dynamic';/);
  expect(a).not.toContain("unsafe");
  expect(a).toContain("connect-src 'self' wss://api.market.test;");
  expect(a).not.toBe(b);
});
