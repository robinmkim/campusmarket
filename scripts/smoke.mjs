// Walks the main journey against a running stack, through the website's own routes as a browser would:
// sign up, post, search, save, chat live, offer, accept, relist, take down. Exits non-zero on the first failure.
// It takes its own listing down at the end; the two "Smoke Test" accounts stay behind.
import assert from "node:assert/strict";
import { randomBytes } from "node:crypto";

const WEB = process.env.WEB_URL ?? "http://localhost:3000";
const API = process.env.API_URL ?? "http://localhost:8080";
const API2 = process.env.API2_URL; // set to also check delivery between two API instances
const run = randomBytes(4).toString("hex");
let passed = 0;

async function step(name, check) {
  try {
    await check();
    passed++;
    console.log(`ok    ${name}`);
  } catch (error) {
    console.error(`FAIL  ${name}\n${error.stack}`);
    process.exit(1);
  }
}

class Browser {
  cookie = "";
  async request(method, path, body, headers = {}) {
    const response = await fetch(WEB + path, {
      method,
      redirect: "manual",
      headers: {
        ...(method === "GET" ? {} : { Origin: WEB }),
        ...(body ? { "Content-Type": "application/json" } : {}),
        ...(this.cookie ? { Cookie: this.cookie } : {}),
        ...headers,
      },
      body: body && JSON.stringify(body),
    });
    this.setCookie = response.headers.get("set-cookie");
    if (this.setCookie) this.cookie = this.setCookie.split(";")[0];
    return response;
  }
  async json(method, path, expected, body) {
    const response = await this.request(method, path, body);
    const text = await response.text();
    assert.equal(response.status, expected, `${method} ${path} gave ${response.status}: ${text.slice(0, 300)}`);
    return text ? JSON.parse(text) : undefined;
  }
  async page(path, ...mustContain) {
    const response = await this.request("GET", path);
    const html = await response.text();
    assert.equal(response.status, 200, `${path} gave ${response.status}`);
    for (const text of mustContain) assert.ok(html.includes(text), `${path} does not contain "${text}"`);
    return { response, html };
  }
  async live(url) {
    const { url: given, ticket } = await this.json("POST", "/api/live", 200);
    const socket = new WebSocket(`${url ?? given}?ticket=${ticket}`);
    const events = [];
    const waiting = [];
    socket.onmessage = ({ data }) => (waiting.length ? waiting.shift()(JSON.parse(data)) : events.push(JSON.parse(data)));
    socket.onerror = () => { throw new Error(`WebSocket to ${url ?? given} failed`); };
    const next = () => events.length ? Promise.resolve(events.shift()) : new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error("no live event within 5 seconds")), 5000);
      waiting.push((event) => { clearTimeout(timer); resolve(event); });
    });
    assert.equal((await next()).type, "ready"); // only now is the server sure to deliver
    return { next, close: () => socket.close() };
  }
}

const visitor = new Browser();
const seller = new Browser();
const buyer = new Browser();
const password = randomBytes(12).toString("hex");
let listing, conversation;

await step("the API reports ready", async () => assert.equal((await fetch(`${API}/actuator/health/readiness`)).status, 200));
await step("the board loads for visitors, with a strict content security policy", async () => {
  const { response } = await visitor.page("/", "CampusMarket", "Log in");
  const policy = response.headers.get("content-security-policy");
  assert.match(policy, /script-src 'self' 'nonce-/);
  assert.doesNotMatch(policy, /unsafe/);
});
await step("private pages send visitors to log in", async () => {
  for (const path of ["/saved", "/selling", "/offers", "/messages", "/listings/new"]) {
    const response = await visitor.request("GET", path);
    // Next.js may have started streaming the loading state, in which case the redirect is inside the page.
    const target = response.headers.get("location") ?? (await response.text());
    assert.ok(target.includes("/login?next="), `${path} did not redirect to login`);
  }
});
await step("two people sign up and the token stays out of reach of page scripts", async () => {
  for (const [browser, who] of [[seller, "seller"], [buyer, "buyer"]]) {
    const body = await browser.json("POST", "/api/session/signup", 200,
      { email: `smoke-${who}-${run}@campus.example`, displayName: `Smoke Test ${who}`, password });
    assert.match(browser.setCookie, /HttpOnly/i);
    assert.match(browser.setCookie, /SameSite=lax/i);
    assert.ok(!JSON.stringify(body).includes("eyJ"), "the response body contains a JWT");
  }
});
await step("writes from another site are refused", async () => {
  const response = await seller.request("POST", "/api/v1/listings", { title: "x" }, { Origin: "http://evil.example" });
  assert.equal(response.status, 403);
});
await step("the seller posts an item and finds it by searching", async () => {
  listing = await seller.json("POST", "/api/v1/listings", 201, {
    title: `Smoke lamp ${run}`, description: "Made by the smoke test", category: "furniture", condition: "GOOD", priceCents: 2000,
  });
  await visitor.page(`/?q=${run}&category=furniture&max=20`, `Smoke lamp ${run}`, "$20");
  await visitor.page(`/?q=${run}&max=19`, "Nothing matches");
  await seller.page(`/listings/${listing.id}`, "Your listing");
  await seller.page(`/listings/${listing.id}/edit`, "Save changes");
  await seller.page("/selling", `Smoke lamp ${run}`);
});
await step("the buyer cannot edit it", async () => {
  await buyer.json("PUT", `/api/v1/listings/${listing.id}`, 403,
    { title: "Mine", description: "x", category: "bikes", condition: "GOOD", priceCents: 1 });
});
await step("the buyer saves it", async () => {
  await buyer.json("PUT", `/api/v1/listings/${listing.id}/favorite`, 204);
  await buyer.page("/saved", `Smoke lamp ${run}`);
});
await step("messages arrive live and are kept", async () => {
  conversation = await buyer.json("POST", `/api/v1/listings/${listing.id}/conversation`, 201);
  const live = await seller.live();
  await buyer.json("POST", `/api/v1/conversations/${conversation.id}/messages`, 201, { body: "Is it still available?" });
  const event = await live.next();
  assert.equal(event.type, "message.created");
  assert.equal(event.data.body, "Is it still available?");
  live.close();
  await seller.page(`/messages/${conversation.id}`, "Is it still available?");
  await seller.page("/messages", "Smoke Test buyer");
});
if (API2) {
  await step("messages cross from one API instance to the other", async () => {
    const live = await seller.live(`${API2.replace(/^http/, "ws")}/ws`);
    await buyer.json("POST", `/api/v1/conversations/${conversation.id}/messages`, 201, { body: "Hello across instances" });
    assert.equal((await live.next()).data.body, "Hello across instances");
    live.close();
  });
}
await step("the seller accepts the buyer's offer and the item is reserved", async () => {
  const live = await buyer.live();
  const offer = await buyer.json("POST", `/api/v1/listings/${listing.id}/offers`, 201, { amountCents: 1800 });
  assert.equal((await live.next()).data.status, "PENDING");
  await seller.page("/offers", "$18", "Accept");
  await seller.json("POST", `/api/v1/offers/${offer.id}/accept`, 200);
  assert.equal((await live.next()).data.status, "ACCEPTED");
  live.close();
  await seller.json("POST", `/api/v1/offers/${offer.id}/accept`, 409);
  await buyer.page("/offers", "Accepted");
  assert.equal((await visitor.json("GET", `/api/v1/listings/${listing.id}`, 200)).status, "RESERVED");
});
await step("the seller relists it and takes it down", async () => {
  await seller.json("PATCH", `/api/v1/listings/${listing.id}/status`, 200, { status: "ACTIVE" });
  await seller.json("DELETE", `/api/v1/listings/${listing.id}`, 204);
  await visitor.json("GET", `/api/v1/listings/${listing.id}`, 404);
});
await step("logging out ends the session", async () => {
  await seller.json("POST", "/api/session/logout", 204);
  await seller.json("GET", "/api/v1/me", 401);
});
console.log(`\n${passed} checks passed`);
process.exit(0);
