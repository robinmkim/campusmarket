# CampusMarket

A student resale marketplace: sign up, post an item, search, save, message the seller, make an offer, accept it.
Next.js and TypeScript in front, a Spring Boot REST API behind, PostgreSQL for data, Redis Pub/Sub and WebSockets for
live updates.

**What this is.** An educational reference implementation, generated with AI assistance in December 2026. It is not a
product, has never been deployed, has no real users, and is not evidence of anyone's past work. Every person and item in
it is made up. Read [docs/STUDY_GUIDE.md](docs/STUDY_GUIDE.md) for what you can honestly say about it, and
[docs/EXERCISES.md](docs/EXERCISES.md) for changes that would make part of it yours.

This folder is meant to be the root of its own repository. GitHub ignores `.github/workflows` anywhere else.

| Document | Contents |
|---|---|
| [docs/API.md](docs/API.md) | REST and WebSocket reference, with curl examples |
| [docs/openapi.yaml](docs/openapi.yaml) | OpenAPI file exported from the running API |
| [docs/STUDY_GUIDE.md](docs/STUDY_GUIDE.md) | Keywords, interview questions and answers tied to the code |
| [docs/EXERCISES.md](docs/EXERCISES.md) | Exercises with acceptance criteria |
| [infra/ecs/README.md](infra/ecs/README.md) | Optional AWS template, never deployed |
| [PROGRESS.md](PROGRESS.md) | What was built and what was observed |

## Run it

You need Docker with the compose plugin, Node 22 or newer, and `openssl`. Java 21 is needed only to run the backend tests.

| Task | Command |
|---|---|
| Create `.env` with random secrets | `./scripts/setup.sh` |
| Build, start and wait until healthy (on a Mac, opens Docker Desktop if it is closed) | `./scripts/run.sh` |
| Check the running stack end to end | `./scripts/smoke.sh` |
| The same, with a second API instance | `./scripts/smoke.sh multi` |
| All tests, lint, typecheck, production build | `./scripts/test.sh` |
| Load and concurrency test, about 90 seconds | `./scripts/loadtest.sh` |
| Stop | `docker compose down` |
| Stop and erase the data | `docker compose down --volumes` |

Then open <http://localhost:3000>. Demo people are `ava.demo@campus.example`, `ben.demo@…`, `chloe.demo@…`, `dev.demo@…`
and `elena.demo@…`; their shared password is the `DEMO_USER_PASSWORD` line in your `.env`. You can also sign up with any
made-up `@campus.example` address. To see live chat, log in as two people, one at `localhost:3000` and one at
`127.0.0.1:3000`, which keep separate cookies.

| Service | Address (this machine only) |
|---|---|
| Website | `127.0.0.1:3000` |
| API and Swagger UI | `127.0.0.1:8080`, `/docs` |
| PostgreSQL | `127.0.0.1:5434` |
| Redis | `127.0.0.1:6380` |

### If something goes wrong

- **A Docker pull or build hangs on macOS.** The credential helper may be stuck. The scripts check for this and work
  around it for that run without changing `~/.docker`. For a manual pull, use an empty config:
  `mkdir -p /tmp/dk && echo '{}' > /tmp/dk/config.json && DOCKER_CONFIG=/tmp/dk DOCKER_HOST=unix://$HOME/.docker/run/docker.sock docker pull redis:7-alpine`
- **A code change does not show up.** Use `scripts/run.sh`. With Compose 2.38.1, `docker compose up --build` left the old
  containers running; building and starting as two steps does not.
- **A port is taken.** Change it in `.env`. If you change the web or API port, change `WEB_ORIGIN` and `WS_PUBLIC_URL` too.
- **No Docker.** `cd frontend && npm ci && npm test` works alone. In `backend/`, `./mvnw test
  -Dtest='AppPropertiesTest,ListingSearchTest,SessionRegistryTest'` runs the unit tests; the rest need containers.

## Architecture

```mermaid
flowchart LR
  B[Browser]
  subgraph Web [Next.js]
    P[Pages, rendered on the server]
    F[Route handlers<br/>cookie to bearer token]
  end
  subgraph Api [Spring Boot, one or more instances]
    R[REST controllers and services]
    W[WebSocket sessions]
  end
  DB[(PostgreSQL)]
  RD[(Redis)]
  B -->|HTTPS or HTTP, httpOnly cookie| P
  B -->|/api/v1| F
  P --> R
  F --> R
  B <-->|/ws with a single-use ticket| W
  R --> DB
  R -->|publish after commit| RD
  RD -->|every instance receives| W
  R -->|login counters, tickets| RD
```

The browser's REST calls go through Next.js, which keeps the token in an `httpOnly` cookie. The WebSocket goes straight
to the API, because Next.js route handlers cannot carry one.

### What happens when a message is sent

1. The browser posts to Next.js, which checks that the request came from its own page and adds the bearer token.
2. The API locks the conversation row, checks the caller belongs to it, inserts the message and commits.
3. Only after the commit, it publishes the event to Redis.
4. Every API instance receives it and writes to the sockets it holds for those two people.
5. Pub/Sub does not store anything. A browser that was offline fetches what it missed when it reconnects.

### What happens when an offer is accepted

1. The API locks the **listing** row, then reads the offer. Two accepts for one item therefore take turns.
2. It rejects the other pending offers, accepts this one and reserves the item, in one transaction.
3. A partial unique index also refuses a second accepted offer, in case later code forgets the lock.

### Where things are

| Path | Contents |
|---|---|
| `backend/src/main/java/com/example/campusmarket/` | One package per feature: `auth`, `listing`, `favorite`, `conversation`, `offer`, `realtime` |
| `backend/src/main/resources/db/migration/` | Schema (Flyway) |
| `backend/src/main/resources/demo-data.json` | Made-up people and items |
| `frontend/src/app/` | Pages and route handlers |
| `frontend/src/components/`, `frontend/src/lib/` | Interface pieces, API clients, live updates |
| `loadtest/` | Load generator and saved results |

## Security choices

- Passwords use BCrypt. Login takes the same work for unknown accounts, and failures are limited per account.
- The JWT holds only a random user id and lasts 60 minutes. Page scripts cannot read it. The cost is that Next.js sits in
  front of every REST call, and a cookie needs protection from cross-site requests (`SameSite=Lax` plus an origin check).
- WebSocket URLs carry a ticket that works once, within 30 seconds, so the token never appears in a URL or log.
- People who are not part of a conversation or offer get 404, so ids cannot be probed.
- Containers run as non-root with no capabilities, publish only on `127.0.0.1`, and all but PostgreSQL have read-only
  file systems. Secrets are generated locally, and the stack refuses to start without them.
- `COOKIE_SECURE=false` and `ws://` are for this local demo only.

## Measured results

All of this was measured on 2026-12-23 on one laptop: Apple M1 Pro (10 cores, 16 GB), macOS, Docker 28.3.0.

### Tests

| Suite | Result | Coverage |
|---|---|---|
| Backend, JUnit with real PostgreSQL and Redis containers | 155 passed (one test runs 20 times) | 96.7% of lines (744/769), 92.6% of branches (187/202) |
| Frontend, Jest | 89 passed | 71.95% of lines overall; components 98.28%, `lib` 99.18%, route handlers 100% |
| Smoke test against the containers, two API instances | 13 checks passed | |

The frontend total is lower because the server-rendered pages have no unit tests. The smoke test and a manual browser
check cover them, and neither counts towards coverage. `scripts/test.sh` took 40 seconds.

To check that the concurrency tests can fail, both database locks were removed in a scratch copy: 31 of the 39 offer
concurrency and conversation tests then failed.

### Load

Treat latency as rough. The load generator, API, PostgreSQL and Redis shared the laptop with an unrelated process using
about 1.5 cores. The load average was 2.70 before the stack started and 25.40 at the end. Each level ran for 8 seconds
against 3,000 listings and 60 users, after a 10-second warm-up. The API was limited to 768 MB. Requests went straight to
the API, not through Next.js.

| Requests | Clients | Requests/s | p50 | p95 | p99 | Failed |
|---|---|---|---|---|---|---|
| Reads | 10 | 2,094 | 4.2 ms | 9.0 ms | 13.8 ms | 0 of 16,761 |
| Reads | 50 | 2,981 | 15.7 ms | 29.9 ms | 38.8 ms | 0 of 23,877 |
| Reads | 100 | 2,735 | 31.7 ms | 77.2 ms | 103.0 ms | 0 of 21,967 |
| Reads and writes | 10 | 1,567 | 4.7 ms | 10.8 ms | 32.9 ms | 0 of 12,683 |
| Reads and writes | 50 | 2,319 | 18.9 ms | 43.1 ms | 64.8 ms | 0 of 18,592 |
| Reads and writes | 100 | 2,242 | 36.2 ms | 107.0 ms | 168.9 ms | 0 of 18,015 |

Throughput stops growing at about 50 clients, so something is saturated by then. The test does not show what.

- **Offer race:** 50 accepts sent at once for one item, 20 times. Each round had exactly one winner (20 accepted, 980
  answered 409).
- **Live messages:** 500 sent across 50 sockets, none lost, p50 45.8 ms and p95 80.8 ms from send to arrival.
- **A bug this test found:** the first run lost 14 of 500 messages. A browser considers a socket open slightly before the
  server has registered it, and messages sent in that gap reached nobody. The server now sends a `ready` frame, and
  clients fetch history only after it.

Raw data, including the run before the fix, is in `loadtest/results/`.

## Limitations

**Security**
- The login limiter fails open: if Redis is down, attempts are not counted.
- Sign-up has no rate limit.
- The login limit is per account. Someone can lock another person out for 15 minutes by failing on purpose, and one
  password tried on many accounts is not caught.
- Email addresses are not verified, and sign-up reveals whether an address is registered.
- Logging out drops the cookie, but the token itself stays valid until it expires. There is no refresh token.
- The API's documentation pages are public. One user can open any number of sockets.
- `npm audit` reports nothing for production packages, but 22 findings (4 high) in the Jest toolchain.

**Features**
- No photos; items show a drawing of their category. No payments, unread counts, notifications, blocking or reporting.

**Design**
- Live updates are at most once. If publishing fails after the commit, the message is saved but appears only on refresh.
- The API needs Redis to start. Once it is running, a Redis outage stops live updates and new sockets only.
- Lists use page numbers and count all matches, which gets slower as data grows.
- There are no metrics, tracing or backups.

**Evidence**
- The load test is one short run on one laptop, and each client waits for a reply before sending again, which hides
  queueing delay. It says nothing about production.
- The GitHub Actions workflow only builds and tests; it deploys nothing. The AWS template was linted but never deployed.
