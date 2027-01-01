#!/bin/bash
# Checks that the web server in front of the live site drops a visitor's Forwarded header. The gateway takes
# the visitor's address from it, so passing it on would let anyone get round the login limit. Needs only Docker.
cd "$(dirname "$0")" || exit 1
run="fitconnect-proxy-check-$$"
trap 'docker rm -f "$run-front" "$run-back" >/dev/null 2>&1; docker network rm "$run" >/dev/null 2>&1' EXIT

docker network create "$run" >/dev/null &&
# Stands in for the gateway and answers with the header it received.
docker run -d --name "$run-back" --network "$run" --network-alias gateway caddy:2-alpine \
  caddy respond --listen :8080 'received:{http.request.header.Forwarded}' >/dev/null &&
docker run -d --name "$run-front" --network "$run" -e SITE_ADDRESS=:80 \
  -v "$PWD/Caddyfile":/etc/caddy/Caddyfile:ro caddy:2-alpine >/dev/null || exit 1

for i in $(seq 20); do
  reply=$(docker exec "$run-front" wget -qO- --header "Forwarded: for=203.0.113.7" http://127.0.0.1/ 2>/dev/null) && break
  sleep 1
done
if [ "$reply" = "received:" ]; then
  echo "Web server check: a made-up Forwarded header is dropped."
else
  echo "Web server check FAILED. The gateway got: ${reply:-no reply}"; exit 1
fi
