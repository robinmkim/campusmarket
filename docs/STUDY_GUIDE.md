# Study guide

Backend paths start at `backend/src/main/java/com/example/campusmarket/`, frontend paths at `frontend/src/`.

## Being honest about this project

It was generated with AI assistance as a reference to learn from.

| Fair to say | Not fair to say |
|---|---|
| "I studied an AI-generated reference marketplace, and I can explain how it works." | "I designed and built a marketplace." |
| "I added X myself. Here is the commit and its test." (once you have) | Anything about users, customers or production |
| "On my laptop, this load test measured…", after running it yourself, with the conditions | "Handles 3,000 requests per second" |
| "It includes an ECS template I have read. It was never deployed." | "Deployed on AWS" |

If asked how much you wrote, answer exactly. The [exercises](EXERCISES.md) are the way to have a better answer.

## A route through the code

1. `backend/src/main/resources/db/migration/V1__schema.sql`: the data and its rules.
2. `offer/DealService.java`: the most interesting logic. Then `OfferConcurrencyTest` in the test folder.
3. `conversation/ConversationService.java`, method `send`.
4. `realtime/`: publisher, subscriber, session registry, tickets.
5. `auth/AuthService.java`, `auth/LoginLimiter.java`, `config/SecurityConfig.java`.
6. `lib/session.ts`, `app/api/v1/[...path]/route.ts`, `lib/use-live.ts`, `components/chat.tsx`.

## Keywords

| Term | Meaning here |
|---|---|
| Pessimistic lock | Lock the row first, then decide. Others wait |
| Partial unique index | Unique only among some rows, such as accepted offers |
| READ COMMITTED | Each query sees what was committed when that query began |
| After-commit event | Published only once the transaction is certain |
| Pub/Sub | Broadcast to whoever is listening now. Nothing is stored |
| At most once | A live event may be lost but is not sent twice |
| Cursor | "Everything after message 41" instead of "page 3" |
| JWT | A signed, readable token. The server checks it without a lookup |
| BFF | Backend for frontend: Next.js holds the token on the browser's behalf |
| CSRF | Another site making your browser send a request with your cookie |
| CSP nonce | A random value per page that lets only its own scripts run |
| Fail open | When a protection is unavailable, let the request through |
| Trigram index | Splits text into three-letter pieces so `%desk%` can use an index |
| Testcontainers | Tests start a real PostgreSQL and Redis in Docker |
| Closed-loop load test | Each client waits for a reply before sending again |

## Questions and answers

**Two people accept different offers for one item at the same moment. What happens?**
Both transactions try to lock the listing row in `DealService.lockPending`. One waits. When it continues, it reads the
offer again, finds it already rejected, and answers 409. The offer is read *after* the lock on purpose: read earlier, it
could be stale. The index `offers_one_accepted_per_listing` is a second line of defence.

**Why lock the listing and not the offer?**
The rule is about the listing: one winner per item. Locking only the offers would let two different offers be accepted at
once. A single lock per operation also avoids deadlocks caused by taking locks in different orders.

**Why not optimistic locking?**
It would work: a version column, and a retry or error on conflict. It suits rare conflicts. Here the lock is short, the
code is simpler without retries, and conflicts are the case being designed for. Exercise 1 uses it where it fits better.

**How do you know the concurrency tests test anything?**
With both lock annotations removed in a scratch copy, 31 of 39 offer concurrency and conversation tests failed. A
concurrency test that passes without the lock is worthless, so this is worth repeating yourself.

**Why does sending a message lock the conversation?**
Ids are assigned at insert, not at commit. Without the lock, message 11 could commit before message 10. A client that then
asks for everything after 11 would never see 10. See the comment in `ConversationService.send`.

**Why publish to Redis after the commit? What can still go wrong?**
Publishing earlier could announce something that is then rolled back. The remaining gap is a crash between commit and
publish: the message is saved, but nobody is told. Clients recover by fetching history. A transactional outbox closes the
gap (exercise 6).

**Why Redis at all?**
Two people may be connected to different API instances. Each instance knows only its own sockets, so something must carry
the event across. Redis also holds login counters and tickets, which all instances must share. Kafka would add storage and
replay, which are not needed because PostgreSQL already has the history.

**Tell me about a bug the load test found.**
14 of 500 live messages vanished. A follow-up run recorded which ones: always the first on a connection. The browser reports a socket as open slightly before
the server registers it. The server now sends `ready` after registering (`realtime/WebSocketConfig.java`), and the client
treats only that as connected (`lib/use-live.ts`). A repeated test covers it. Say that you studied this bug, not that you
found it.

**Why not put the JWT in the WebSocket URL?**
URLs end up in logs. Browsers cannot set headers on a WebSocket, so the client swaps its token for a ticket that works once
within 30 seconds. `GETDEL` makes reading and deleting it a single step, so two connections cannot share one.

**Cookie or localStorage for the token?**
Any script on the page can read localStorage, so one XSS bug leaks the token. An `httpOnly` cookie prevents copying, though
a malicious script could still act while the page is open. Cookies bring CSRF, handled by `SameSite=Lax` and an origin
check. Here it also adds a hop through Next.js.

**What does logging out do?**
It deletes the cookie. A token copied earlier works until it expires, at most 60 minutes. That is the price of not looking
tokens up. Exercise 2 adds revocation.

**Why hash a password for an account that does not exist?**
Otherwise unknown emails would answer faster, which reveals who is registered. Sign-up still reveals it with a 409. Fixing
that needs email verification.

**Redis goes down. What happens?**
REST calls keep working. Live updates and new sockets stop. The login limiter fails open: rejecting everyone would turn a
cache outage into a login outage, while BCrypt still slows guessing. A bank might choose the opposite.

**Why 404 instead of 403 for someone else's conversation?**
A 403 confirms that it exists.

**How does search work, and when does it stop working?**
Each word must appear in the title or description, using `LIKE` with trigram indexes. User text is always a bound
parameter, and `%` and `_` are escaped. There is no ranking, typo tolerance or stemming, and words shorter than three
letters cannot use the index well. PostgreSQL full-text search is the next step.

**What do your load numbers mean?**
About 2,000 to 3,000 requests per second on one laptop that also ran the load generator and other work. Useful for
comparing two versions on the same machine, not for predicting production. Clients wait for each reply, so queueing delay
is understated. Averages hide slow requests, which is why p95 and p99 are listed.

**96.7% line coverage. So it is well tested?**
Coverage says which lines ran, not whether anything checked the result. The lock experiment above is stronger evidence. The
frontend total is 72%, because pages have no unit tests.

**What would you fix first before real use?**
Email verification, limits on sign-up and by address, token revocation, reporting and blocking users, then metrics.
