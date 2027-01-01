#!/bin/bash
# Run on your own computer: switches on email codes on the server and sets the admin login.
# Usage: bash setup-live.command user@server your.domain [ssh options]
# Nothing typed here is saved on this computer or shown on screen.
server="$1"; domain="$2"; shift 2 2>/dev/null
[ -n "$server" ] && [ -n "$domain" ] || { echo "Usage: bash setup-live.command user@server your.domain [ssh options]"; exit 1; }
address_rule="^[^[:space:]@'\"]+@[^[:space:]@'\"]+\.[a-z]+$"

read -r -p "Gmail address that sends the codes: " sender
echo "Create an app password at https://myaccount.google.com/apppasswords (2-Step Verification must be on)."
read -r -s -p "Paste the 16-letter app password (hidden), then press Enter: " secret; echo
secret="${secret//[[:space:]]/}"
nbsp=$'\xc2\xa0'   # Google's page can copy these instead of normal spaces
secret="${secret//$nbsp/}"
if [[ ! "$sender" =~ $address_rule || ! "$secret" =~ ^[a-z]{16}$ ]]; then
  echo "That does not look right (an app password is 16 letters). Nothing was changed."; exit 1
fi

read -r -p "Admin email: " admin
read -r -s -p "New admin password, 10 to 64 characters (hidden): " password; echo
read -r -s -p "Type it again: " again; echo
[[ "$admin" =~ $address_rule ]] || { echo "Enter a real email address for the admin. Nothing was changed."; exit 1; }
[ "$password" = "$again" ] || { echo "The two passwords differ. Nothing was changed."; exit 1; }
if [ "${#password}" -lt 10 ] || [ "${#password}" -gt 64 ] || [[ "$password" == *\'* ]]; then
  echo "Use 10 to 64 characters without the ' sign. Nothing was changed."; exit 1
fi

echo "Sending a test email to $sender..."
printf 'user = "%s:%s"\n' "$sender" "$secret" |
  curl -sS -K - --url smtps://smtp.gmail.com:465 --mail-from "$sender" --mail-rcpt "$sender" \
    --upload-file <(printf 'From: %s\nTo: %s\nSubject: FitConnect email test\n\nEmail sending works.\n' "$sender" "$sender") ||
  { echo "Gmail refused. Check the address and app password. Nothing was changed."; exit 1; }

# Single quotes keep $ and other signs in the password exactly as typed.
printf "MAIL_USERNAME=%s\nMAIL_PASSWORD=%s\nADMIN_EMAIL=%s\nADMIN_PASSWORD='%s'\n" "$sender" "$secret" "$admin" "$password" |
  ssh "$@" "$server" "cd fitconnect && bash server-settings.sh '$domain'"
