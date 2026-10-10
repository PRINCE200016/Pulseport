#!/usr/bin/env bash
# PulsePort smoke test: health, Platform Admin login and the platform dashboard.
#
# Usage:
#   scripts/smoke-test.sh <base-url> <admin-email> [--change-password]
#
# The password is read from PULSEPORT_SMOKE_PASSWORD or prompted for (never echoed). If the account
# still has its initial password, --change-password sets a new one (PULSEPORT_SMOKE_NEW_PASSWORD or
# prompted). Requires curl. Exits 0 when every check passes, 1 otherwise.
#
# Example:
#   scripts/smoke-test.sh https://pulseport-api-staging.onrender.com admin@pulseport.com

set -uo pipefail

if [ $# -lt 2 ]; then
  echo "Usage: $0 <base-url> <admin-email> [--change-password]" >&2
  exit 2
fi

BASE_URL="${1%/}"
EMAIL="$2"
CHANGE_PASSWORD="${3:-}"
# Render free instances sleep when idle; the first request can take about a minute.
WARM_UP_SECONDS="${WARM_UP_SECONDS:-120}"
FAILURES=0

green() { printf '\033[32m%s\033[0m\n' "$1"; }
red() { printf '\033[31m%s\033[0m\n' "$1"; }
pass() { green "[PASS] $1"; }
fail() { FAILURES=$((FAILURES + 1)); red "[FAIL] $1"; }

read_secret() { # <env var name> <prompt>
  local value="${!1:-}"
  if [ -z "$value" ]; then
    read -r -s -p "$2: " value </dev/tty
    echo >&2
  fi
  printf '%s' "$value"
}

json_escape() { # escapes backslash and double quote for a JSON string value
  local s="${1//\\/\\\\}"
  printf '%s' "${s//\"/\\\"}"
}

json_field() { # <json> <field>: first string or number value of "field" (flat lookup, no jq needed)
  printf '%s' "$1" | sed -n "s/.*\"$2\":\"\{0,1\}\([^\",}]*\).*/\1/p" | head -n 1
}

# Sets STATUS and BODY. Arguments: method path [json-body] [bearer-token]
call() {
  local method="$1" path="$2" body="${3:-}" token="${4:-}"
  local args=(-s -o /tmp/pulseport-smoke.$$ -w '%{http_code}' -X "$method" --max-time 60
              -H 'Accept: application/json')
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$body" ] && args+=(-H 'Content-Type: application/json' --data-binary @-)
  STATUS=$(printf '%s' "$body" | curl "${args[@]}" "$BASE_URL$path" 2>/dev/null || echo 000)
  BODY=$(cat /tmp/pulseport-smoke.$$ 2>/dev/null || true)
  rm -f /tmp/pulseport-smoke.$$
}

detail() { echo "(HTTP $STATUS, errorCode=$(json_field "$BODY" errorCode), requestId=$(json_field "$BODY" requestId))"; }

echo "PulsePort smoke test against $BASE_URL"

# 1. Health (no database access); retried while a sleeping instance wakes up
deadline=$(( $(date +%s) + WARM_UP_SECONDS ))
while :; do
  call GET /api/v1/health
  [ "$STATUS" = "200" ] && break
  [ "$(date +%s)" -ge "$deadline" ] && break
  sleep 5
done
if [ "$STATUS" = "200" ] && [ "$(json_field "$BODY" status)" = "UP" ]; then
  pass "GET /api/v1/health is UP"
else
  fail "GET /api/v1/health (HTTP $STATUS)"; exit 1
fi

# 2. Login
PASSWORD=$(read_secret PULSEPORT_SMOKE_PASSWORD "Password for $EMAIL")
call POST /api/v1/auth/login "{\"identifier\":\"$(json_escape "$EMAIL")\",\"password\":\"$(json_escape "$PASSWORD")\"}"
TOKEN=$(json_field "$BODY" accessToken)
if [ "$STATUS" != "200" ] || [ -z "$TOKEN" ]; then
  fail "POST /api/v1/auth/login $(detail)"; exit 1
fi
pass "POST /api/v1/auth/login as $(json_field "$BODY" role)"

# 3. First login: the initial password must be changed before anything else works
if [ "$(json_field "$BODY" mustChangePassword)" = "true" ]; then
  if [ "$CHANGE_PASSWORD" != "--change-password" ]; then
    fail "The account still has its initial password. Run again with --change-password to set a new one."
    exit 1
  fi
  NEW_PASSWORD=$(read_secret PULSEPORT_SMOKE_NEW_PASSWORD "New password (at least 8 characters)")
  call POST /api/v1/auth/change-password \
    "{\"currentPassword\":\"$(json_escape "$PASSWORD")\",\"newPassword\":\"$(json_escape "$NEW_PASSWORD")\"}" "$TOKEN"
  NEW_TOKEN=$(json_field "$BODY" accessToken)
  if [ "$STATUS" = "200" ] && [ -n "$NEW_TOKEN" ]; then
    pass "POST /api/v1/auth/change-password"
    TOKEN="$NEW_TOKEN"
  else
    fail "POST /api/v1/auth/change-password $(detail)"; exit 1
  fi
fi

# 4. Platform dashboard (needs a PLATFORM_ADMIN token and the database)
call GET /api/v1/platform/dashboard "" "$TOKEN"
if [ "$STATUS" = "200" ] && [ "$(json_field "$BODY" success)" = "true" ]; then
  pass "GET /api/v1/platform/dashboard (totalGyms=$(json_field "$BODY" totalGyms))"
else
  fail "GET /api/v1/platform/dashboard $(detail)"
fi

# 5. API docs must not be public in production (informational for local dev)
call GET /v3/api-docs
if [ "$STATUS" = "200" ]; then
  echo "[INFO] /v3/api-docs is enabled (expected only in the dev profile)"
else
  pass "/v3/api-docs is not exposed"
fi

if [ "$FAILURES" -gt 0 ]; then
  red "$FAILURES check(s) failed"; exit 1
fi
green "All smoke checks passed"
exit 0
