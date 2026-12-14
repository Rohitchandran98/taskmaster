#!/usr/bin/env bash
# Quick end to end check against a running app (needs curl and python3).
# Usage: BASE_URL=http://localhost:8080 ./scripts/smoke-test.sh
set -euo pipefail

BASE="${BASE_URL:-http://localhost:8080}/api/v1"
PY="$(command -v python3 || command -v python)"
RUN="$(date +%s)$RANDOM"
TMP="$(mktemp -d)"
trap 'kill "${SSE_PID:-0}" 2>/dev/null || true; rm -rf "$TMP"' EXIT

json() { "$PY" -c "import json,sys; d=json.load(sys.stdin); print(eval('d'+sys.argv[1]))" "$1"; }
step() { printf '\n== %s\n' "$*"; }
check() { # check <expected-status> <actual-status> <label>
  if [[ "$1" != "$2" ]]; then echo "FAIL: $3 (expected HTTP $1, got $2)"; exit 1; fi
  echo "ok: $3 (HTTP $2)"
}
call() { # call <method> <path> <token|-> [json-body]  -> prints body to $TMP/body, returns status
  local auth=() data=()
  [[ "$3" != "-" ]] && auth=(-H "Authorization: Bearer $3")
  [[ $# -ge 4 ]] && data=(-H 'Content-Type: application/json' --data "$4")
  curl -s -o "$TMP/body" -w '%{http_code}' -X "$1" "${auth[@]}" "${data[@]}" "$BASE$2"
}

ALICE="alice.$RUN@example.com"; BOB="bob.$RUN@example.com"

step "Register Alice and Bob"
check 201 "$(call POST /auth/register - "{\"email\":\"$ALICE\",\"password\":\"Passw0rd!\",\"fullName\":\"Alice\"}")" "register alice"
check 201 "$(call POST /auth/register - "{\"email\":\"$BOB\",\"password\":\"Passw0rd!\",\"fullName\":\"Bob\"}")" "register bob"
BOB_ID=$(json "['id']" < "$TMP/body")

step "Login"
check 200 "$(call POST /auth/login - "{\"email\":\"$ALICE\",\"password\":\"Passw0rd!\"}")" "login alice"
A_TOKEN=$(json "['accessToken']" < "$TMP/body")
check 200 "$(call POST /auth/login - "{\"email\":\"$BOB\",\"password\":\"Passw0rd!\"}")" "login bob"
B_TOKEN=$(json "['accessToken']" < "$TMP/body")
check 401 "$(call POST /auth/login - "{\"email\":\"$ALICE\",\"password\":\"wrong-pass1\"}")" "wrong password rejected"
check 200 "$(call GET /users/me "$A_TOKEN")" "GET /users/me"

step "Create team, invite Bob, Bob accepts"
check 201 "$(call POST /teams "$A_TOKEN" '{"name":"Launch squad","description":"Smoke test team"}')" "create team"
TEAM_ID=$(json "['id']" < "$TMP/body")
check 201 "$(call POST "/teams/$TEAM_ID/invitations" "$A_TOKEN" "{\"email\":\"$BOB\"}")" "invite bob"
INV_ID=$(json "['id']" < "$TMP/body")
check 200 "$(call GET /invitations "$B_TOKEN")" "bob lists invitations"
check 200 "$(call POST "/invitations/$INV_ID/accept" "$B_TOKEN")" "bob accepts"
echo "members: $(call GET "/teams/$TEAM_ID/members" "$A_TOKEN" >/dev/null; json "[0]['user']['fullName'], len(d)" < "$TMP/body")"

step "Bob opens the SSE notification stream"
curl -s -N "$BASE/notifications/stream" -H "Authorization: Bearer $B_TOKEN" > "$TMP/sse" &
SSE_PID=$!
sleep 1

step "Alice creates a task and assigns it to Bob"
DUE=$("$PY" -c "import datetime; print(datetime.date.today()+datetime.timedelta(days=3))")
check 201 "$(call POST /tasks "$A_TOKEN" "{\"title\":\"Prepare launch checklist\",\"description\":\"List every step for go-live.\",\"dueDate\":\"$DUE\",\"priority\":\"HIGH\",\"teamId\":$TEAM_ID}")" "create task"
TASK_ID=$(json "['id']" < "$TMP/body")
check 200 "$(call PUT "/tasks/$TASK_ID/assignee" "$A_TOKEN" "{\"assigneeId\":$BOB_ID}")" "assign to bob"
check 200 "$(call GET /tasks/assigned-to-me "$B_TOKEN")" "bob: assigned-to-me"
echo "bob's tasks: $(json "['totalElements']" < "$TMP/body")"

step "Comments and attachments"
check 201 "$(call POST "/tasks/$TASK_ID/comments" "$B_TOKEN" '{"body":"On it - draft by tomorrow"}')" "bob comments"
echo "launch notes" > "$TMP/notes.txt"
# relative path because Windows curl can not read /tmp paths
STATUS=$(cd "$TMP" && curl -s -o body -w '%{http_code}' -H "Authorization: Bearer $B_TOKEN" -F "file=@notes.txt;type=text/plain" "$BASE/tasks/$TASK_ID/attachments")
check 201 "$STATUS" "bob uploads attachment"
ATT_URL=$(json "['downloadUrl']" < "$TMP/body")
STATUS=$(curl -s -o "$TMP/dl" -w '%{http_code}' -H "Authorization: Bearer $A_TOKEN" "${BASE%/api/v1}$ATT_URL")
check 200 "$STATUS" "alice downloads attachment ($(cat "$TMP/dl"))"

step "Search, filter, summary"
check 200 "$(call GET "/tasks?q=checklist&status=OPEN&teamId=$TEAM_ID&sort=dueDate,asc" "$A_TOKEN")" "search + filter"
echo "matches: $(json "['totalElements']" < "$TMP/body")"
check 200 "$(call GET "/tasks/$TASK_ID/summary" "$A_TOKEN")" "summary"
echo "summary: $(json "['summary']" < "$TMP/body")"

step "Bob completes the task"
check 200 "$(call POST "/tasks/$TASK_ID/complete" "$B_TOKEN")" "complete"
echo "status: $(json "['status']" < "$TMP/body")"

step "Notifications Bob received over SSE"
sleep 1
grep '^event:' "$TMP/sse" || true
grep -q 'event:TASK_ASSIGNED' "$TMP/sse" && echo "ok: TASK_ASSIGNED delivered" || { echo "FAIL: no TASK_ASSIGNED event"; exit 1; }

step "Logout"
check 204 "$(call POST /auth/logout "$A_TOKEN")" "alice logs out"
check 401 "$(call GET /users/me "$A_TOKEN")" "old token rejected"

printf '\nSMOKE TEST PASSED\n'
