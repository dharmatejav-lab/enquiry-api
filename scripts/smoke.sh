#!/usr/bin/env bash
# Runs one enquiry through a running API and its real PostgreSQL. Needs curl and jq.
# Uses API_KEY from the environment, or from .env in the repository root.
set -euo pipefail

ENV_FILE="$(dirname "$0")/../.env"
if [ -z "${API_KEY:-}" ] && [ -f "$ENV_FILE" ]; then
  API_KEY=$(sed -n 's/^API_KEY=//p' "$ENV_FILE" | tr -d '\r')
fi
if [ -z "${API_KEY:-}" ]; then
  echo "FAIL: set API_KEY, in the environment or in .env" >&2
  exit 1
fi
AUTH="X-API-Key: $API_KEY"

HOST="${1:-http://localhost:8080}"
BASE="$HOST/api/v1/enquiries"
KEY="smoke-$(date +%s)-$$"
BODY='{"name":"Asha Rao","email":"asha@example.com","phone":"+91 90000 00000","businessName":"Asha Bakes",
"serviceType":"WEBSITE","budget":"OVER_75K","timeline":"WITHIN_1_MONTH",
"message":"We are a small bakery and we need a website with a menu and an enquiry form."}'

# call <expected status> <curl args...>: prints the response body, or fails.
call() {
  local want="$1" out status
  shift
  out=$(curl -sS -w '\n%{http_code}' -H 'Content-Type: application/json' "$@")
  status="${out##*$'\n'}"
  if [ "$status" != "$want" ]; then
    echo "FAIL: expected $want, got $status" >&2
    echo "${out%$'\n'*}" >&2
    exit 1
  fi
  echo "${out%$'\n'*}"
}

# check <what> <json> <jq condition>
check() {
  if ! jq -e "$3" <<<"$2" >/dev/null; then
    echo "FAIL: $1" >&2
    echo "$2" >&2
    exit 1
  fi
  echo "ok: $1"
}

created=$(call 201 -X POST "$BASE" -H "Idempotency-Key: $KEY" -d "$BODY")
id=$(jq -r .id <<<"$created")
check "create returns only the id and status" "$created" 'keys == ["id","status"] and .status == "NEW"'

call 200 "$HOST/actuator/health" >/dev/null
echo "ok: health needs no key"

call 401 "$BASE" >/dev/null
call 401 "$BASE/$id" >/dev/null
call 401 "$BASE" -H "X-API-Key: not-the-key" >/dev/null
call 401 "$BASE/$id/status" -X PATCH -d '{"status":"SPAM"}' >/dev/null
call 401 "$BASE/$id/draft-reply" -X POST >/dev/null
call 401 "$BASE/$id/drafts" >/dev/null
echo "ok: everything else is refused without the right key"

replay=$(call 200 -X POST "$BASE" -H "Idempotency-Key: $KEY" -d "$BODY")
check "same key returns the same enquiry" "$replay" ".id == \"$id\""

call 409 -X POST "$BASE" -H "Idempotency-Key: $KEY" -d "${BODY/Asha Rao/Someone Else}" >/dev/null
echo "ok: same key with a different body is refused"

call 400 -X POST "$BASE" -d '{"name":""}' >/dev/null
echo "ok: invalid enquiry is refused"

fetched=$(call 200 -H "$AUTH" "$BASE/$id")
check "with the key, the enquiry scores 95 and is HOT" "$fetched" '.score == 95 and .band == "HOT" and .status == "NEW"'
check "breakdown survives the database and adds up" "$fetched" '([.scoreBreakdown[].points] | add) == .score'

call 409 -H "$AUTH" -X POST "$BASE/$id/draft-reply" >/dev/null
echo "ok: a NEW enquiry cannot have a draft"

call 200 -H "$AUTH" -X PATCH "$BASE/$id/status" -d '{"status":"TRIAGED"}' >/dev/null
draft=$(call 201 -H "$AUTH" -X POST "$BASE/$id/draft-reply")
check "draft is written for the lead" "$draft" '.template == "HOT" and (.body | startswith("Hi Asha,"))'

drafts=$(call 200 -H "$AUTH" "$BASE/$id/drafts")
check "draft is stored" "$drafts" 'length == 1'

draft_url="$BASE/$id/drafts/$(jq -r .id <<<"$draft")"
edited=$(call 200 -H "$AUTH" -X PUT "$draft_url" -d '{"body":"Hi Asha, edited by a person.","version":0}')
check "draft can be edited" "$edited" '.body == "Hi Asha, edited by a person." and .status == "DRAFT" and .version == 1'
call 409 -H "$AUTH" -X POST "$draft_url/approve" -d '{"version":0}' >/dev/null
echo "ok: text the approver has not seen cannot be approved"
approved=$(call 200 -H "$AUTH" -X POST "$draft_url/approve" -d '{"version":1}')
check "draft can be approved" "$approved" '.status == "APPROVED" and .approvedAt != null and .version == 2'
reopened=$(call 200 -H "$AUTH" -X PUT "$draft_url" -d '{"body":"Hi Asha, changed again.","version":2}')
check "editing takes the approval away" "$reopened" '.status == "DRAFT" and .approvedAt == null'
call 401 "$draft_url/approve" -X POST -d '{"version":3}' >/dev/null
echo "ok: approving needs the key"

listed=$(call 200 -H "$AUTH" "$BASE?status=DRAFTED&minScore=70&size=100")
check "list filters by status and score" "$listed" "any(.items[]; .id == \"$id\") and all(.items[]; .status == \"DRAFTED\" and .score >= 70)"

closed=$(call 200 -H "$AUTH" -X PATCH "$BASE/$id/status" -d '{"status":"CLOSED"}')
check "enquiry can be closed" "$closed" '.status == "CLOSED"'
call 409 -H "$AUTH" -X POST "$draft_url/approve" -d '{"version":3}' >/dev/null
echo "ok: drafts of a closed enquiry cannot be changed"

echo "All smoke checks passed."
