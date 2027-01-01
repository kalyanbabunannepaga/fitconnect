#!/bin/bash
# Tests and starts FitConnect using only Docker. Output is also saved to build-log.txt.
cd "$(dirname "$0")" || exit 1
set -o pipefail

bash create-env.sh || exit 1
export DB_PASSWORD="$(grep '^DB_PASSWORD=' .env | tail -1 | cut -d= -f2-)"

{
  docker compose -p fitconnect up -d --wait db &&
  # An existing database keeps its old password, so set the one from .env (sent on stdin, never shown).
  echo "alter user fitconnect password '$DB_PASSWORD';" |
    docker compose -p fitconnect exec -T db psql -q -U fitconnect -d fitconnect &&
  { docker compose -p fitconnect exec -T db psql -U fitconnect -c "create database fitconnect_test" 2>/dev/null || true; } &&
  docker run --rm --network fitconnect_default \
    -v "$PWD":/app -w /app \
    -e DB_URL=jdbc:postgresql://db:5432/fitconnect_test -e DB_PASSWORD \
    gradle:8.14-jdk21 gradle clean check --no-daemon &&
  docker run --rm --network fitconnect_default \
    -v "$PWD/profile":/app -w /app \
    -e DB_URL=jdbc:postgresql://db:5432/fitconnect_test -e DB_PASSWORD \
    gradle:8.14-jdk21 gradle clean check --no-daemon &&
  docker run --rm -v "$PWD/gateway":/app -w /app \
    gradle:8.14-jdk21 gradle clean check --no-daemon &&
  bash check-proxy.sh &&
  docker compose -p fitconnect up -d --build &&
  echo "Waiting for the app..." &&
  curl -sf -o /dev/null --retry 40 --retry-delay 3 --retry-all-errors http://localhost:8080/api/sessions &&
  for i in $(seq 40); do
    [ "$(curl -s -o /dev/null -w "%{http_code}" -X POST http://localhost:8080/api/auth/refresh)" = 401 ] && break
    sleep 3
  done &&
  echo "MCP check: tools an AI app can see (logged in as the admin from .env)" &&
  token=$(curl -s -H "Content-Type: application/json" \
    -d "{\"email\":\"$(grep '^ADMIN_EMAIL=' .env | cut -d= -f2-)\",\"password\":\"$(grep '^ADMIN_PASSWORD=' .env | cut -d= -f2-)\"}" \
    http://localhost:8080/api/auth/login | sed -n 's/.*"token":"\([^"]*\)".*/\1/p') &&
  curl -sf -H "Authorization: Bearer $token" -H "Content-Type: application/json" \
    -H "Accept: application/json, text/event-stream" \
    -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}' http://localhost:8080/mcp |
    grep -oE '"name":"(list_classes|my_bookings|book_class|reschedule_booking|cancel_booking)"' | cut -d'"' -f4 | tr '\n' ' ' && echo &&
  echo "Rate limit check: 15 wrong logins in a row (401 = wrong password, 429 = blocked)" &&
  for i in $(seq 15); do
    curl -s -o /dev/null -w "%{http_code} " -H "Content-Type: application/json" \
      -d '{"email":"nobody@example.com","password":"not-a-real-one"}' http://localhost:8080/api/auth/login
  done && echo &&
  echo "Started. Open http://localhost:8080"
} 2>&1 | tee build-log.txt
