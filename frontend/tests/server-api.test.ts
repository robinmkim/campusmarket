/** @jest-environment node */
import { apiGet, getMe, requireMe } from "@/lib/server-api";
import { ApiError } from "@/lib/problem";

jest.mock("server-only", () => ({}));
let token: string | undefined;
jest.mock("next/headers", () => ({ cookies: async () => ({ get: () => (token ? { value: token } : undefined) }) }));
jest.mock("next/navigation", () => ({ redirect: (to: string) => { throw new Error(`redirect ${to}`); } }));

const upstream = jest.fn();
const denied = () => Response.json({ code: "unauthenticated", detail: "Log in to continue." }, { status: 401 });
beforeEach(() => {
  upstream.mockReset();
  global.fetch = upstream as unknown as typeof fetch;
  token = "jwt";
});

test("sends the login and never caches", async () => {
  upstream.mockResolvedValue(Response.json([1]));
  expect(await apiGet("/me/offers")).toEqual([1]);
  expect(upstream.mock.calls[0][1]).toMatchObject({ headers: { Authorization: "Bearer jwt" }, cache: "no-store" });
});

test("a stale login does not hide public pages, but does block private ones", async () => {
  upstream.mockResolvedValueOnce(denied()).mockResolvedValueOnce(Response.json(["public"]));
  expect(await apiGet("/listings", { public: true })).toEqual(["public"]);
  expect(upstream.mock.calls[1][1].headers).toEqual({});
  upstream.mockResolvedValueOnce(denied());
  await expect(apiGet("/me/offers")).rejects.toThrow(ApiError);
});

test("getMe tells logged out apart from broken", async () => {
  token = undefined;
  expect(await getMe()).toBeNull();
  expect(upstream).not.toHaveBeenCalled();
  token = "jwt";
  upstream.mockResolvedValueOnce(denied());
  expect(await getMe()).toBeNull();
  upstream.mockResolvedValueOnce(new Response("oops", { status: 500 }));
  await expect(getMe()).rejects.toThrow(ApiError);
});

test("requireMe returns the person or sends them to log in and back", async () => {
  upstream.mockResolvedValueOnce(Response.json({ id: "1" }));
  expect(await requireMe("/offers")).toEqual({ id: "1" });
  token = undefined;
  await expect(requireMe("/listings/1/edit")).rejects.toThrow("redirect /login?next=%2Flistings%2F1%2Fedit");
});
