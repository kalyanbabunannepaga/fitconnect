#!/bin/bash
# Double-click to switch the chat to a real language model (Groq, free tier).
# The key is saved only in the .env file on this computer.
cd "$(dirname "$0")" || exit 1
[ -f .env ] || { echo "Run 'bash run.sh' once first."; exit 1; }

echo "A Groq page is opening. Sign in, press 'Create API Key' and copy the key."
open "https://console.groq.com/keys" 2>/dev/null
echo
read -r -s -p "Paste the key here (it stays hidden), then press Enter: " key
echo
if [[ ! "$key" =~ ^gsk_[A-Za-z0-9]+$ ]]; then
  echo "That does not look like a Groq key (it starts with gsk_). Nothing was changed."
  exit 1
fi

tmp=$(umask 077; mktemp .env.XXXXXX) || exit 1
grep -v -E '^LLM_(API_KEY|MODEL)=' .env > "$tmp"
printf 'LLM_API_KEY=%s\nLLM_MODEL=openai/gpt-oss-120b\n' "$key" >> "$tmp"
mv "$tmp" .env
echo "Key saved. Building and starting the app (a few minutes)..."
bash run.sh
