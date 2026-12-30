# enquiry-api

[![CI](https://github.com/dharmatejav-lab/enquiry-api/actions/workflows/ci.yml/badge.svg)](https://github.com/dharmatejav-lab/enquiry-api/actions/workflows/ci.yml)

A Java 17 and Spring Boot API that takes in small-business enquiries, scores each one with clear rules, and saves draft replies for a human to review.

**Draft, don't send.** There is no email code in this project. A draft is a row in the database until a person does something with it.

```mermaid
flowchart LR
    form[Website form] -->|POST /enquiries| api[Controller<br/>validation]
    api --> service[EnquiryService]
    service --> scorer[LeadScorer<br/>fixed rules]
    service --> composer[DraftReplyComposer<br/>fixed templates]
    service --> db[(PostgreSQL<br/>Flyway schema)]
```

## Run it

You need Docker. First make an API key, once. It goes in `.env`, which Git ignores (on Windows, run this in Git Bash):

```bash
echo "API_KEY=$(openssl rand -hex 32)" >> .env
```

Then start it:

```bash
docker compose up --build
```

The API is then at `http://localhost:8080`. To run one enquiry through every step (needs `curl` and `jq`; reads the key from `.env`):

```bash
scripts/smoke.sh
```

To run the tests (needs Java 17 or later, no database):

```bash
./mvnw verify
```

## Endpoints

All paths start with `/api/v1`. Creating an enquiry is public. Every other endpoint needs the key.

| Method | Path | What it does |
|---|---|---|
| POST | `/enquiries` | **Public.** Validates, scores and stores an enquiry. Returns only its `id` and `status` |
| GET | `/enquiries` | Lists enquiries, newest first. Optional: `status`, `minScore`, `page`, `size` (up to 100) |
| GET | `/enquiries/{id}` | One enquiry with its score breakdown |
| PATCH | `/enquiries/{id}/status` | Moves it to the next status |
| POST | `/enquiries/{id}/draft-reply` | Writes and stores a draft reply. Sends nothing |
| GET | `/enquiries/{id}/drafts` | The drafts for an enquiry, oldest first |
| PUT | `/enquiries/{id}/drafts/{draftId}` | Edits a draft. Body: `body` (up to 5,000 characters) and `version` |
| POST | `/enquiries/{id}/drafts/{draftId}/approve` | Approves a draft. Body: `version`. Sends nothing |

`GET /actuator/health` reports whether the API and its database are up. It needs no key.

```bash
curl -X POST http://localhost:8080/api/v1/enquiries \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: form-123' \
  -d '{
    "name": "Asha Rao",
    "email": "asha@example.com",
    "businessName": "Asha Bakes",
    "serviceType": "WEBSITE",
    "budget": "BETWEEN_25K_AND_75K",
    "timeline": "WITHIN_1_MONTH",
    "message": "We are a small bakery and we need a website with a menu."
  }'
```

- `serviceType`: `WEBSITE`, `AI_ASSISTANT`, `AUTOMATION`, `ONLINE_STORE`, `OTHER`
- `budget` (optional): `OVER_75K`, `BETWEEN_25K_AND_75K`, `UNDER_25K`, `NOT_STATED`
- `timeline` (optional): `ASAP`, `WITHIN_1_MONTH`, `ONE_TO_THREE_MONTHS`, `LATER`, `NOT_STATED`
- `phone` and `businessName` are optional. `message` is 20 to 2,000 characters.

The answer is a receipt, with no score or spam flag, so a sender cannot learn how to get past the checks:

```json
{"id": "7f8c1a52-3a55-4a0e-9a55-0b8c1f6f2d11", "status": "NEW"}
```

To read the enquiry and its score, send the key:

```bash
curl http://localhost:8080/api/v1/enquiries -H "X-API-Key: $API_KEY"
```

## API docs

With Docker Compose, Swagger UI is at <http://localhost:8080/swagger-ui.html> and the OpenAPI description at `/v3/api-docs`. To call a protected endpoint from the page, press **Authorize** and paste your key.

Both can be read without the key, so the app leaves them off unless `API_DOCS=true`. Docker Compose turns them on for local use; set `API_DOCS=false` in `.env` to turn them off.

## API key and rate limits

- The key comes from the `API_KEY` environment variable: at least 32 visible characters, no spaces. There is no default, and the app will not start without it. To change it, edit `.env` and run `docker compose up` again.
- A missing or wrong key gets `401`.
- Creating an enquiry is limited to 10 a minute for each client address and 60 a minute for everyone together. Each limit allows that many at once and then refills steadily. Over it, the answer is `429` with a `Retry-After` header in seconds. Invalid and repeated requests count too. The limits are set in `application.yml`.
- The counts are kept in memory, and `X-Forwarded-For` is ignored.

Errors use the standard problem format (RFC 9457). Validation errors add an `errors` object with a message for each field.

## Status flow

```mermaid
stateDiagram-v2
    [*] --> NEW
    NEW --> TRIAGED
    NEW --> SPAM
    TRIAGED --> DRAFTED: draft reply created
    TRIAGED --> CLOSED
    TRIAGED --> SPAM
    DRAFTED --> CLOSED
    DRAFTED --> SPAM
```

Any other move returns `409 Conflict`.

## Reviewing drafts

A draft starts as `DRAFT` and a person can approve it, which makes it `APPROVED`. Approving records the decision and the time. It sends nothing.

- Send the `version` you read. If the draft changed in the meantime, you get `409`, so only text you have seen is approved.
- Editing an approved draft puts it back to `DRAFT`.
- Drafts of a `CLOSED` or `SPAM` enquiry cannot be edited or approved.

## Scoring rules

Every enquiry gets 0 to 100 points, and each rule records its points and its reason in `scoreBreakdown`.

| Rule | Points |
|---|---|
| Service | One of the four on offer: 25. Other: 5 |
| Budget | Over ₹75k: 25. ₹25k-75k: 20. Under ₹25k: 10. Not stated: 0 |
| Timeline | Within 1 month: 20. ASAP: 15. 1-3 months: 15. Later: 5. Not stated: 0 |
| Business name | Given: 8 |
| Phone | Given: 7 |
| Message | 200+ characters: 15. 50-199: 10. Under 50: 5 |

**Bands:** 70 and above is `HOT`, 40 to 69 is `WARM`, below 40 is `COLD`. The band picks the reply template.

**Spam check:** more than 3 links, or more than half the letters in capitals (in a message with at least 20 letters), caps the score at 10 and adds a `SPAM_SUSPECT` flag. It never changes the status. A person decides that.

## Design decisions

- **Rules, not AI, for scoring.** The same enquiry always gets the same score, and every point can be explained.
- **Idempotency keys.** A form that is submitted twice with the same `Idempotency-Key` creates one enquiry: the second call returns the first receipt with `200`. The same key with a different body is a `409`. A unique constraint in PostgreSQL settles requests that arrive together.
- **Optimistic locking.** If two people change the same enquiry at once, the slower one gets a `409` instead of silently overwriting the other.
- **Flyway owns the schema.** Hibernate only validates against it, so a mismatch stops the app at startup.

## Tests

151 unit and controller tests, all passing in the [CI run of 29 December 2026](https://github.com/dharmatejav-lab/enquiry-api/actions/runs/52528493298).

- Unit tests cover the scoring rules and their boundaries, the status flow, the reply templates and the service.
- Controller tests cover each endpoint, its error responses, the API key and the rate limits.
- CI runs those on every push to `main` and every pull request. It then starts the API with a real PostgreSQL through Docker Compose and runs `scripts/smoke.sh`, which also exercises the migration and the queries.

## Not in this version

**Don't put this on the internet as it is.** Enquiries hold names, emails and phone numbers, so Docker Compose only opens the API to your own machine. Before any deployment it still needs:

- HTTPS, or the key travels in plain text.
- A real database password. The one in this repository is for local development.
- A decision on client addresses: behind a proxy, every caller would share one rate limit.

There are also no user accounts: one key gives full access.

Also left out: sending email, AI-written replies, a user interface and deployment.

---

Built by [Dharma](https://github.com/dharmatejav-lab) at [Dharma Labs](https://dharmalabs.in).
