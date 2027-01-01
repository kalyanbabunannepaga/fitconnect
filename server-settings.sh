#!/bin/bash
# Runs on the server. Reads the email sender and admin login from standard input as NAME=value lines,
# saves them in .env and restarts the site. Never prints the values. setup-live.command calls it.
cd "$(dirname "$0")" || exit 1
names='^(MAIL_USERNAME|MAIL_PASSWORD|ADMIN_EMAIL|ADMIN_PASSWORD)='
new=$(grep -E "$names.+")
if [ "$(grep -c . <<< "$new")" -ne 4 ]; then
  echo "Expected an email sender and an admin login. Nothing was changed."; exit 1
fi
[ -f .env ] || { echo "No .env here. Run deploy.sh first."; exit 1; }
tmp=$(umask 077; mktemp .env.XXXXXX) || exit 1
grep -vE "$names" .env > "$tmp"
printf '%s\n' "$new" >> "$tmp"
mv "$tmp" .env
echo "Saved. Restarting the site (a few minutes)..."
${DEPLOY:-sudo bash deploy.sh "$1"} > "$HOME/settings.log" 2>&1 &&
  echo "Done. Email codes are on and the admin login is set." ||
  { echo "The restart failed. See settings.log on the server."; exit 1; }
