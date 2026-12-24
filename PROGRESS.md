# Progress and observed results

Everything below was observed on 2026-12-23 on one Apple M1 Pro laptop. Nothing was deployed or published.

| Milestone | Observed |
|---|---|
| Backend API, schema, demo data | 155 JUnit tests pass with real PostgreSQL and Redis; lines 96.7%, branches 92.6% |
| Website | 89 Jest tests pass; lint, typecheck and production build clean; lines 71.95% overall |
| Docker Compose stack | All four services healthy; non-root; no automatic restart |
| Smoke test | 12 checks pass; 13 with a second API instance |
| Browser check, 1280 and 375 pixels wide | Sign up, post, save, offer, chat both ways, accept. The other person's page updated without a reload |
| API stopped during a chat | The draft was kept, the page said it was reconnecting, and chat resumed by itself |
| Load test | No failed requests; no lost live messages; one winner in each of 20 offer races. Numbers are in the README |
| AWS template | `cfn-lint` clean. Never deployed |
| GitHub Actions workflow | All four jobs passed on GitHub's Linux runner on 24 December, in a private repository |

## Problems found while checking, and fixed

- **Live messages lost just after connecting** (14 of 500 in the first load run). Fixed with a `ready` frame. The run before
  the fix is kept in `loadtest/results/`.
- **A refused WebSocket origin used up the ticket.** The origin is now checked first.
- **`docker compose up --build` left old containers running** with Compose 2.38.1. Scripts build and start separately.
- **A stuck macOS credential helper hung every build.** Scripts detect it within 5 seconds and work around it.
  On 24 December the helper worked again, and the stack built and passed all checks without the workaround.
- **Logging out looked successful even when it failed.** It now reports the failure.
- **The chat said messages "still go through" while the server was down.** Reworded.

- **One test passed only on macOS.** The first GitHub run failed: the demo data test was connecting to the shared database instead of its
  own, and passed only when it happened to run first. The test setup was fixed, and the suite passes in both alphabetical and reverse order.

## Not checked

- Linux beyond the GitHub Actions run; Windows or Intel Macs; browsers other than the Chromium one built into the desktop app; screen readers.
- Behaviour over hours, or with a large database.
