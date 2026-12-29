#!/usr/bin/env bash
# Runs one enquiry through a running API and its real PostgreSQL. Needs curl and jq.
set -euo pipefail

BASE="${1:-http://localhost:8080}/api/v1/enquiries"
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
    echo "FAIL: expected $want, got $status for: $*" >&2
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
check "new enquiry scores 95 and is HOT" "$created" '.score == 95 and .band == "HOT" and .status == "NEW"'

replay=$(call 200 -X POST "$BASE" -H "Idempotency-Key: $KEY" -d "$BODY")
check "same key returns the same enquiry" "$replay" ".id == \"$id\""

call 409 -X POST "$BASE" -H "Idempotency-Key: $KEY" -d "${BODY/Asha Rao/Someone Else}" >/dev/null
echo "ok: same key with a different body is refused"

call 400 -X POST "$BASE" -d '{"name":""}' >/dev/null
echo "ok: invalid enquiry is refused"

fetched=$(call 200 "$BASE/$id")
check "breakdown survives the database and adds up" "$fetched" '([.scoreBreakdown[].points] | add) == .score'

call 409 -X POST "$BASE/$id/draft-reply" >/dev/null
echo "ok: a NEW enquiry cannot have a draft"

call 200 -X PATCH "$BASE/$id/status" -d '{"status":"TRIAGED"}' >/dev/null
draft=$(call 201 -X POST "$BASE/$id/draft-reply")
check "draft is written for the lead" "$draft" '.template == "HOT" and (.body | startswith("Hi Asha,"))'

drafts=$(call 200 "$BASE/$id/drafts")
check "draft is stored" "$drafts" 'length == 1'

listed=$(call 200 "$BASE?status=DRAFTED&minScore=70&size=100")
check "list filters by status and score" "$listed" "any(.items[]; .id == \"$id\") and all(.items[]; .status == \"DRAFTED\" and .score >= 70)"

closed=$(call 200 -X PATCH "$BASE/$id/status" -d '{"status":"CLOSED"}')
check "enquiry can be closed" "$closed" '.status == "CLOSED"'

echo "All smoke checks passed."
