// Load test for the CampusMarket API. Plain Node, no packages. Run it with scripts/loadtest.sh, which starts a
// separate empty stack so that the demo data is not touched.
//
// Method: a closed loop. Each of N workers sends a request, waits for the answer, and sends the next. Closed loops
// understate how bad latency gets when a server falls behind, because the workers slow down with it, so read these
// as "what N busy clients see" and not as "what happens at X requests per second".
import http from "node:http";
import os from "node:os";
import { randomBytes } from "node:crypto";
import { mkdirSync, writeFileSync } from "node:fs";
import { performance } from "node:perf_hooks";

const API = new URL(process.env.API_URL ?? "http://localhost:18080");
const num = (name, fallback) => Number(process.env[name] ?? fallback);
const USERS = num("USERS", 60);
const LISTINGS = num("LISTINGS", 3000);
const LEVEL_SECONDS = num("SECONDS_PER_LEVEL", 8);
const WARMUP = num("WARMUP_SECONDS", 10);
const LEVELS = (process.env.CONCURRENCY ?? "10,50,100").split(",").map(Number);
const ROUNDS = num("ACCEPT_ROUNDS", 20);
const OFFERS = Math.min(num("OFFERS_PER_ROUND", 50), USERS - 1);

const agent = new http.Agent({ keepAlive: true, maxSockets: Infinity });
const run = randomBytes(3).toString("hex");
const loadAverage = () => os.loadavg().map((n) => Math.round(n * 100) / 100); // 1, 5 and 15 minutes

function call(method, path, token, body) {
  return new Promise((resolve) => {
    const started = performance.now();
    const text = body === undefined ? undefined : JSON.stringify(body);
    const done = (status, data) => resolve({ status, ms: performance.now() - started, data });
    const req = http.request({
      agent, method, path: `/api/v1${path}`, hostname: API.hostname, port: API.port, timeout: 15_000,
      headers: {
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(text ? { "Content-Type": "application/json", "Content-Length": Buffer.byteLength(text) } : {}),
      },
    }, (res) => {
      const chunks = [];
      res.on("data", (c) => chunks.push(c));
      res.on("end", () => done(res.statusCode, Buffer.concat(chunks)));
      res.on("error", () => done("connection", null));
    });
    req.on("timeout", () => req.destroy());
    req.on("error", () => done("connection", null));
    req.end(text);
  });
}

async function must(expected, ...args) {
  const res = await call(...args);
  if (res.status !== expected) throw new Error(`${args[0]} ${args[1]} gave ${res.status}: ${res.data}`);
  return res.data.length ? JSON.parse(res.data) : undefined;
}

/** Runs jobs a few at a time. */
async function inParallel(limit, jobs) {
  const results = [];
  let next = 0;
  await Promise.all(Array.from({ length: limit }, async () => {
    while (next < jobs.length) {
      const i = next++;
      results[i] = await jobs[i]();
    }
  }));
  return results;
}

const pick = (list) => list[Math.floor(Math.random() * list.length)];
const WORDS = "desk lamp chair monitor calculus kettle bike lock jacket boots shelf keyboard guitar rug mirror pan".split(" ");
const CATEGORIES = ["textbooks", "electronics", "furniture", "clothing", "bikes", "kitchen"];
const newListing = () => ({
  title: `${pick(WORDS)} ${pick(WORDS)}`, description: `A ${pick(WORDS)} with a ${pick(WORDS)}. Pick up on campus.`,
  category: pick(CATEGORIES), condition: pick(["NEW", "LIKE_NEW", "GOOD", "FAIR"]), priceCents: Math.floor(Math.random() * 20_000),
});

console.log(`Preparing ${USERS} users and ${LISTINGS} listings`);
const users = await inParallel(4, Array.from({ length: USERS }, (_, i) => async () => {
  const res = await must(201, "POST", "/auth/signup", null,
    { email: `load-${run}-${i}@campus.example`, displayName: `Load ${i}`, password: randomBytes(12).toString("hex") });
  return { id: res.user.id, token: res.accessToken };
}));
const listings = await inParallel(16, Array.from({ length: LISTINGS }, (_, i) => async () => {
  const seller = users[i % USERS];
  return { id: (await must(201, "POST", "/listings", seller.token, newListing())).id, seller };
}));
const conversations = await inParallel(16, Array.from({ length: 200 }, () => async () => {
  const listing = pick(listings);
  const buyer = pick(users.filter((u) => u !== listing.seller));
  const res = await call("POST", `/listings/${listing.id}/conversation`, buyer.token);
  return { id: JSON.parse(res.data).id, buyer, seller: listing.seller };
}));

const reads = {
  browse: { weight: 40, run: () => call("GET", `/listings?page=${Math.floor(Math.random() * 5)}`, pick(users).token) },
  search: { weight: 25, run: () => call("GET", `/listings?q=${pick(WORDS)}+${pick(WORDS)}`, pick(users).token) },
  filter: { weight: 15, run: () => call("GET", `/listings?category=${pick(CATEGORIES)}&maxPriceCents=8000&sort=PRICE_ASC`, pick(users).token) },
  detail: { weight: 20, run: () => call("GET", `/listings/${pick(listings).id}`, pick(users).token) },
};
const scale = (set, factor) => Object.fromEntries(Object.entries(set).map(([k, v]) => [k, { ...v, weight: v.weight * factor }]));
const mixed = {
  ...scale(reads, 0.75),
  favorite: { weight: 8, run: () => call(Math.random() < 0.7 ? "PUT" : "DELETE", `/listings/${pick(listings).id}/favorite`, pick(users).token) },
  sendMessage: { weight: 8, run: () => { const c = pick(conversations); return call("POST", `/conversations/${c.id}/messages`, pick([c.buyer, c.seller]).token, { body: "Is Tuesday good?" }); } },
  readMessages: { weight: 6, run: () => { const c = pick(conversations); return call("GET", `/conversations/${c.id}/messages`, c.buyer.token); } },
  post: { weight: 3, run: () => call("POST", "/listings", pick(users).token, newListing()) },
};

const round = (n) => Math.round(n * 10) / 10;
function summarize(samples) {
  const sorted = samples.map((s) => s.ms).sort((a, b) => a - b);
  const at = (p) => round(sorted[Math.max(0, Math.ceil(sorted.length * p) - 1)]); // nearest rank
  const statuses = {};
  for (const s of samples) statuses[s.status] = (statuses[s.status] ?? 0) + 1;
  const failed = samples.filter((s) => typeof s.status !== "number" || s.status >= 400).length;
  return { requests: samples.length, failed, statuses, p50: at(0.5), p95: at(0.95), p99: at(0.99), max: at(1) };
}

async function scenario(name, mix, concurrency, seconds) {
  const total = Object.values(mix).reduce((sum, m) => sum + m.weight, 0);
  const choose = () => {
    let r = Math.random() * total;
    for (const [op, m] of Object.entries(mix)) if ((r -= m.weight) < 0) return [op, m];
    return Object.entries(mix)[0];
  };
  const samples = [];
  const started = performance.now();
  const end = started + seconds * 1000;
  await Promise.all(Array.from({ length: concurrency }, async () => {
    while (performance.now() < end) {
      const [op, m] = choose();
      const { status, ms } = await m.run();
      samples.push({ op, status, ms });
    }
  }));
  const elapsed = (performance.now() - started) / 1000;
  const byOperation = {};
  for (const op of Object.keys(mix)) {
    const own = samples.filter((s) => s.op === op);
    if (own.length) byOperation[op] = summarize(own);
  }
  return { scenario: name, concurrency, seconds: round(elapsed), requestsPerSecond: round(samples.length / elapsed), ...summarize(samples), byOperation };
}

const loadBefore = loadAverage();
console.log(`Warming up for ${WARMUP}s (not counted)`);
await scenario("warmup", mixed, 20, WARMUP);

const results = [];
for (const [name, mix] of [["reads", reads], ["mixed", mixed]]) {
  for (const concurrency of LEVELS) {
    const r = await scenario(name, mix, concurrency, LEVEL_SECONDS);
    results.push(r);
    console.log(`${name.padEnd(6)} ${String(concurrency).padStart(4)} clients  ${String(r.requestsPerSecond).padStart(7)} req/s  p50 ${r.p50} ms  p95 ${r.p95} ms  p99 ${r.p99} ms  failed ${r.failed}/${r.requests}`);
  }
}

// Live delivery: from just before the POST that sends a message until the other person's socket receives it.
const delivery = [];
const talkers = conversations.slice(0, 50);
await Promise.all(talkers.map(async (c) => {
  const { ticket } = await must(201, "POST", "/ws-tickets", c.seller.token);
  const socket = new WebSocket(`ws://${API.host}/ws?ticket=${ticket}`);
  await new Promise((resolve, reject) => { socket.onmessage = resolve; socket.onerror = reject; });
  socket.onmessage = null; // that was the "ready" frame
  for (let i = 0; i < 10; i++) {
    const body = randomBytes(8).toString("hex");
    const started = performance.now();
    const arrived = new Promise((resolve) => {
      const timer = setTimeout(() => resolve({ status: "lost", ms: 5000 }), 5000);
      const listen = ({ data }) => {
        if (JSON.parse(data).data?.body !== body) return;
        clearTimeout(timer);
        socket.removeEventListener("message", listen);
        resolve({ status: 200, ms: performance.now() - started });
      };
      socket.addEventListener("message", listen);
    });
    await call("POST", `/conversations/${c.id}/messages`, c.buyer.token, { body });
    delivery.push({ ...(await arrived), position: i });
  }
  socket.close();
}));
const live = {
  sockets: talkers.length, ...summarize(delivery),
  // Position within its connection of each message that never arrived. All zeros would mean a race at connect time.
  lostPositions: delivery.filter((d) => d.status === "lost").map((d) => d.position),
};
console.log(`live   ${live.sockets} sockets  p50 ${live.p50} ms  p95 ${live.p95} ms  lost ${live.failed}/${live.requests} ${live.lostPositions}`);

// Correctness under contention: every offer on one item is accepted at the same moment.
const violations = [];
const contention = [];
for (let i = 0; i < ROUNDS; i++) {
  const seller = users[0];
  const listing = await must(201, "POST", "/listings", seller.token, newListing());
  const buyers = users.slice(1, OFFERS + 1);
  const offers = await inParallel(10, buyers.map((buyer) => async () =>
    (await must(201, "POST", `/listings/${listing.id}/offers`, buyer.token, { amountCents: 100 })).id));
  const answers = await Promise.all(offers.map((id) => call("POST", `/offers/${id}/accept`, seller.token)));
  contention.push(...answers);
  const wins = answers.filter((a) => a.status === 200).length;
  const refused = answers.filter((a) => a.status === 409).length;
  const after = await must(200, "GET", `/listings/${listing.id}`, null);
  // Read back what was stored instead of trusting the accept responses.
  const stored = await inParallel(10, buyers.map((buyer) => async () =>
    (await must(200, "GET", "/me/offers?box=SENT&size=1", buyer.token)).items[0].status));
  const accepted = stored.filter((s) => s === "ACCEPTED").length;
  const rejected = stored.filter((s) => s === "REJECTED").length;
  if (wins !== 1 || refused !== OFFERS - 1 || after.status !== "RESERVED" || accepted !== 1 || rejected !== OFFERS - 1) {
    violations.push({ round: i, wins, refused, listing: after.status, accepted, rejected });
  }
}
const { failed: _expected409s, ...acceptTimes } = summarize(contention);
const accepts = { rounds: ROUNDS, offersPerRound: OFFERS, violations, ...acceptTimes };
console.log(`accept ${OFFERS} at once, ${ROUNDS} rounds: ${violations.length} rounds broke the one-winner rule`);

const report = {
  note: "Rough numbers. Load generator, API, PostgreSQL and Redis shared one laptop with whatever else was running; see loadAverage. Not a capacity estimate.",
  finishedAt: new Date().toISOString(),
  machine: {
    cpu: os.cpus()[0].model, cores: os.cpus().length, memoryGB: Math.round(os.totalmem() / 2 ** 30),
    os: `${os.platform()} ${os.release()}`, node: process.version, docker: process.env.DOCKER_INFO,
    loadAverage: { beforeStackStarted: process.env.LOAD_BEFORE_STACK?.trim(), beforeWarmup: loadBefore, afterwards: loadAverage() },
  },
  settings: { apiInstances: 1, users: USERS, listings: LISTINGS, warmupSeconds: WARMUP, secondsPerLevel: LEVEL_SECONDS, latencyUnit: "ms" },
  scenarios: results, liveDelivery: live, concurrentAccepts: accepts,
};
const out = new URL("./results/", import.meta.url);
mkdirSync(out, { recursive: true });
const file = new URL(`${report.finishedAt.slice(0, 19).replaceAll(":", "")}.json`, out);
writeFileSync(file, JSON.stringify(report, null, 2) + "\n");
console.log(`\nSaved ${file.pathname.split("/").slice(-3).join("/")}`);
process.exit(violations.length || results.some((r) => r.failed) || live.failed ? 1 : 0);
