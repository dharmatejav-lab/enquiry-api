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

You need Docker.

```bash
docker compose up --build
```

The API is then at `http://localhost:8080`. To run one enquiry through every step (needs `curl` and `jq`):

```bash
scripts/smoke.sh
```

To run the tests (needs Java 17 or later, no database):

```bash
./mvnw verify
```

## Endpoints

All paths start with `/api/v1`.

| Method | Path | What it does |
|---|---|---|
| POST | `/enquiries` | Validates, scores and stores an enquiry |
| GET | `/enquiries` | Lists enquiries, newest first. Optional: `status`, `minScore`, `page`, `size` (up to 100) |
| GET | `/enquiries/{id}` | One enquiry with its score breakdown |
| PATCH | `/enquiries/{id}/status` | Moves it to the next status |
| POST | `/enquiries/{id}/draft-reply` | Writes and stores a draft reply. Sends nothing |
| GET | `/enquiries/{id}/drafts` | The drafts for an enquiry, oldest first |

`GET /actuator/health` reports whether the API and its database are up.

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
- **Idempotency keys.** A form that is submitted twice with the same `Idempotency-Key` creates one enquiry: the second call returns the first result with `200`. The same key with a different body is a `409`. A unique constraint in PostgreSQL settles requests that arrive together.
- **Optimistic locking.** If two people change the same enquiry at once, the slower one gets a `409` instead of silently overwriting the other.
- **Flyway owns the schema.** Hibernate only validates against it, so a mismatch stops the app at startup.

## Tests

- Unit tests cover the scoring rules and their boundaries, the status flow, the reply templates and the service.
- Controller tests cover each endpoint and its error responses.
- CI runs those on every push to `main` and every pull request. It then starts the API with a real PostgreSQL through Docker Compose and runs `scripts/smoke.sh`, which also exercises the migration and the queries.

## Not in this version

**There is no login or API key, so don't put this on the internet as it is.** Enquiries hold names, emails and phone numbers. Docker Compose only opens the API to your own machine for that reason.

Also left out: sending email, AI-written replies, a user interface and deployment.

---

Built by [Dharma](https://github.com/dharmatejav-lab) at [Dharma Labs](https://dharmalabs.in).
