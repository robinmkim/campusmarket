# API reference

Base URL `http://localhost:8080/api/v1`. While the stack runs, Swagger UI is at <http://localhost:8080/docs>. The exported
schema is [openapi.yaml](openapi.yaml).

## Conventions

- JSON in and out. Prices are whole cents. Times are UTC in ISO 8601.
- Send `Authorization: Bearer <accessToken>`. Tokens come from sign-up or login and last 60 minutes.
- Lists take `page` (0 to 1000) and `size` (1 to 50), except messages, which use a cursor.
- Errors are `application/problem+json` with a stable `code`. Validation errors also list fields under `errors`.
- Something you may not know about answers 404. Something you can see but not change answers 403.

## Try it

```bash
API=http://localhost:8080/api/v1
PASSWORD=$(sed -n 's/^DEMO_USER_PASSWORD=//p' .env)
TOKEN=$(curl -s $API/auth/login -H 'Content-Type: application/json' \
  -d "{\"email\":\"ava.demo@campus.example\",\"password\":\"$PASSWORD\"}" | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')
curl -s "$API/listings?q=desk&sort=PRICE_ASC&size=3"
curl -s $API/me -H "Authorization: Bearer $TOKEN"
```

## Endpoints

### Accounts

| Request | Login | Notes |
|---|---|---|
| `POST /auth/signup` | no | 201. `email`, `displayName`, `password`. The email must be `@campus.example` |
| `POST /auth/login` | no | Eight failures in 15 minutes lock that account's login (429) |
| `GET /me` | yes | The caller |

### Listings

| Request | Login | Notes |
|---|---|---|
| `GET /categories` | no | |
| `GET /listings` | no | Available items only. Filters: `q`, `category`, `condition`, `minPriceCents`, `maxPriceCents`. `sort`: `NEWEST`, `PRICE_ASC`, `PRICE_DESC` |
| `GET /listings/{id}` | no | |
| `POST /listings` | yes | 201 |
| `PUT /listings/{id}` | seller | Only while `ACTIVE` |
| `PATCH /listings/{id}/status` | seller | `{"status":"SOLD"}`, or `"ACTIVE"` to put a reserved item back |
| `DELETE /listings/{id}` | seller | Hides the item and closes its offers. Safe to repeat. Sold items answer 409 |
| `GET /me/listings` | yes | |
| `PUT` or `DELETE /listings/{id}/favorite` | yes | 204. Safe to repeat |
| `GET /me/favorites` | yes | |

`condition` is `NEW`, `LIKE_NEW`, `GOOD` or `FAIR`. Search matches items containing every word in the title or description.

### Messages

| Request | Login | Notes |
|---|---|---|
| `POST /listings/{id}/conversation` | buyer | 201 when new, 200 when it already exists |
| `GET /conversations`, `GET /conversations/{id}` | member | |
| `GET /conversations/{id}/messages` | member | `after` or `before` a message id, and `limit` up to 100. `hasMore` says whether to continue |
| `POST /conversations/{id}/messages` | member | 201. `{"body":"…"}` |

### Offers

| Request | Login | Notes |
|---|---|---|
| `POST /listings/{id}/offers` | buyer | `{"amountCents":7500}`, 1 to 1,000,000. One pending offer per buyer and item |
| `GET /me/offers?box=SENT` or `RECEIVED` | yes | |
| `POST /offers/{id}/accept` | seller | Reserves the item and rejects the other offers |
| `POST /offers/{id}/reject` | seller | |
| `POST /offers/{id}/withdraw` | buyer | |

```mermaid
stateDiagram-v2
  [*] --> ACTIVE
  ACTIVE --> RESERVED: offer accepted
  RESERVED --> ACTIVE: put back up
  ACTIVE --> SOLD
  RESERVED --> SOLD
  ACTIVE --> REMOVED: deleted
  RESERVED --> REMOVED: deleted
```

## Live updates

1. `POST /ws-tickets` returns `{"ticket":"…"}`, which works once, within 30 seconds.
2. Open `ws://localhost:8080/ws?ticket=…` from an allowed origin.
3. Wait for `{"type":"ready"}`. Before it, events may not reach you.
4. Fetch what you missed with `GET /conversations/{id}/messages?after=<last id>`.

| Frame | `data` |
|---|---|
| `ready` | none |
| `message.created` | The message |
| `offer.changed` | Offer id, listing id and new status |

The socket only sends. Text from the client closes it with 1003. It closes with 4401 when the login expires. Delivery is
at most once, so repeat step 4 after every reconnect.

## Error codes

| Status | Codes |
|---|---|
| 400 | `validation_failed`, `malformed_body`, `email_domain`, `password_too_long`, `own_listing`, `unknown_category`, `bad_cursor` |
| 401 | `unauthenticated`, `bad_credentials` |
| 403 | `forbidden` |
| 404 | `not_found` |
| 409 | `email_taken`, `listing_not_active`, `listing_sold`, `offer_pending`, `offer_not_pending`, `bad_transition`, `contention` |
| 429 | `too_many_attempts` |
| 500 | `internal_error` |
