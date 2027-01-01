#!/bin/bash
# Starts or updates FitConnect on a public server with HTTPS.
# Usage: bash deploy.sh <public IPv4 address, or a domain that points to this server>
cd "$(dirname "$0")" || exit 1

[ -n "$1" ] || { echo "Usage: bash deploy.sh <public IPv4 address or domain>"; exit 1; }
export SITE_ADDRESS="$1"
# A certificate needs a name. sslip.io turns 1-2-3-4.sslip.io into 1.2.3.4, free and without an account.
if [[ "$1" =~ ^[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  SITE_ADDRESS="${1//./-}.sslip.io"
fi

bash create-env.sh &&
docker compose -p fitconnect -f docker-compose.yml -f docker-compose.server.yml up -d --build &&
# Replaced containers can swap addresses, and the gateway remembers the old ones until it restarts.
docker compose -p fitconnect -f docker-compose.yml -f docker-compose.server.yml restart gateway &&
echo "Waiting for https://$SITE_ADDRESS ..." &&
curl -sf -o /dev/null --retry 60 --retry-delay 3 --retry-all-errors "https://$SITE_ADDRESS/api/sessions" &&
echo "Started. Open https://$SITE_ADDRESS (the admin login is in .env)" ||
{ echo "It did not start. Check that ports 80 and 443 are open, then look at: docker compose -p fitconnect logs"; exit 1; }
