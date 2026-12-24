# Exercises

Do these on your own branch, in your own commits. Write the failing test first. An exercise is done when its criteria are
met and `./scripts/test.sh` passes. There are no solutions here.

**Warm-up**

A. Remove `@Lock` from `ListingRepository`, run `OfferConcurrencyTest`, and explain one failure in your own words. Put it back.

B. Run `./scripts/smoke.sh multi`, then read how `scripts/smoke.mjs` gets a message from one API instance to the other. Draw
the path from memory.

C. Run `./scripts/loadtest.sh` on your machine. Write down your numbers and conditions, and explain any difference.

**1. Do not lose edits (small).** Two browser tabs edit one listing; today the last save wins silently.
- `GET /listings/{id}` returns an `ETag`, and `PUT` requires a matching `If-Match`.
- A stale edit answers 412, a missing header 428, and neither changes the row.
- The edit form explains the conflict without discarding what was typed.
- A test runs two simultaneous edits, and exactly one succeeds.

**2. Real logout (small).** Logging out should end the token.
- After logout, the same token gets 401 on every API instance, and its sockets close.
- The record of revoked tokens cleans itself up.
- You have written down what happens when Redis is unavailable, and why.

**3. Safe retries when sending (medium).** A lost reply makes people send a message twice.
- The client sends an idempotency key, and repeating a request returns the original message.
- Twenty simultaneous requests with one key create one row.
- The same key with different text answers 422.

**4. Unread counts (medium).**
- Each conversation shows its unread count, and the menu shows the total.
- Opening a conversation clears it in the person's other tabs without a reload.
- The conversation list still runs a fixed number of queries, however long it is.

**5. Faster paging (medium).** Page 1000 reads and discards everything before it.
- `GET /listings` accepts a cursor for each sort order, including ties.
- Items added while someone is paging are never skipped or repeated.
- You compare `EXPLAIN ANALYZE` for a deep page before and after, on at least 100,000 rows.

**6. Never lose an event (large).** Close the gap between commit and publish with a transactional outbox.
- The event is stored in the same transaction as the change.
- Stopping Redis for 30 seconds during traffic loses nothing once it is back.
- Two instances do not publish in the wrong order within a conversation, and clients ignore duplicates.

**7. Better abuse limits (medium).**
- One password tried on many accounts from one address is slowed down, and sign-up is limited.
- A person cannot be locked out indefinitely by a stranger.
- The client address cannot be faked with a header, and you can explain which proxy you trust.

**8. Photos (large).**
- Sellers add up to four, and files that are not really images are refused whatever their name says.
- Location data is removed, and size is limited before the file is fully read.
- One seller cannot attach or delete another's photos.

**9. Measure before improving (medium).** Throughput levels off near 50 clients.
- You name the limiting resource, with evidence from metrics or a profiler rather than a guess.
- One change, measured at least three times before and after, with the spread reported, even if it did not help.
