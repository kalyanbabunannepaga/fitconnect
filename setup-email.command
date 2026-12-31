#!/bin/bash
# Double-click to switch on login codes sent from your Gmail address.
# The app password is saved only in the .env file on this computer.
cd "$(dirname "$0")" || exit 1
[ -f .env ] || { echo "Run 'bash run.sh' once first."; exit 1; }

echo "A Google page is opening. 2-Step Verification must be on for your account."
echo "Create an app password there (any name, for example FitConnect) and copy the 16 letters."
open "https://myaccount.google.com/apppasswords" 2>/dev/null
echo
read -r -p "Gmail address to send from: " address
read -r -s -p "Paste the app password (it stays hidden), then press Enter: " secret
echo
secret="${secret//[[:space:]]/}"
nbsp=$'\xc2\xa0'   # Google's page can copy these instead of normal spaces
secret="${secret//$nbsp/}"
if [[ ! "$address" =~ ^[^[:space:]@]+@[^[:space:]@]+$ || ! "$secret" =~ ^[a-z]{16}$ ]]; then
  echo "That does not look right (an app password is 16 letters). Nothing was changed."
  echo "Received ${#secret} characters for the password. Your normal Google password will not work."
  exit 1
fi

tmp=$(umask 077; mktemp .env.XXXXXX) || exit 1
grep -v -E '^MAIL_(USERNAME|PASSWORD)=' .env > "$tmp"
printf 'MAIL_USERNAME=%s\nMAIL_PASSWORD=%s\n' "$address" "$secret" >> "$tmp"
mv "$tmp" .env
echo "Saved. Building and starting the app (a few minutes)..."
bash run.sh
