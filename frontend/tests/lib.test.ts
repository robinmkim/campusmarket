import { centsToInput, formatPrice, parseDollars } from "@/lib/money";
import { toApiError } from "@/lib/problem";
import { safeNext } from "@/lib/safe-next";
import { retryDelay } from "@/lib/use-live";
import { mergeMessages } from "@/components/chat";
import { message } from "./fixtures";

describe("money", () => {
  test.each([
    ["25", 2500], ["12.5", 1250], ["12.50", 1250], ["19.99", 1999], ["$1,200", 120000], ["0", 0], [" 7 ", 700],
    ["1.005", null], ["", null], ["-5", null], ["1e3", null], ["12,50", null], ["abc", null], ["99999999", null],
  ])("parses %j as %p", (text, cents) => expect(parseDollars(text)).toBe(cents));

  test("round-trips every cent value in a range that floats get wrong", () => {
    for (let c = 0; c < 5000; c++) expect(parseDollars(centsToInput(c))).toBe(c);
  });

  test.each([[0, "Free"], [500, "$5"], [1250, "$12.50"], [1205, "$12.05"], [123456, "$1,234.56"]])(
    "shows %p as %s", (cents, text) => expect(formatPrice(cents)).toBe(text));
});

describe("safeNext", () => {
  test.each([
    ["/offers", "/offers"], ["/?q=lamp", "/?q=lamp"], [undefined, "/"], [["/a"], "/"], ["", "/"],
    ["https://evil.test", "/"], ["//evil.test", "/"], ["/\\evil.test", "/"], ["/\t/evil.test", "/"],
    ["javascript:alert(1)", "/"],
  ])("%j goes to %s", (value, expected) => expect(safeNext(value)).toBe(expected));
});

describe("toApiError", () => {
  test("keeps the API's code, detail and field errors", async () => {
    const res = { status: 400, json: async () => ({ code: "validation_failed", detail: "Fix it", errors: { a: "b" } }) };
    const e = await toApiError(res as unknown as Response);
    expect(e.problem).toEqual({ status: 400, code: "validation_failed", detail: "Fix it", errors: { a: "b" } });
  });
  test("copes with a body that is not JSON", async () => {
    const res = { status: 502, json: async () => { throw new SyntaxError("<html>"); } };
    expect((await toApiError(res as unknown as Response)).message).toMatch(/Try again/);
  });
});

test("retry delays grow, are capped and are spread out", () => {
  expect(retryDelay(0, 1)).toBe(1000);
  expect(retryDelay(3, 1)).toBe(8000);
  expect(retryDelay(20, 1)).toBe(30_000);
  expect(retryDelay(3, 0)).toBe(4000);
});

test("mergeMessages sorts and drops duplicates", () => {
  expect(mergeMessages([message(1), message(3)], [message(2), message(3)]).map((m) => m.id)).toEqual([1, 2, 3]);
});
