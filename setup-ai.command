#!/bin/bash
# Double-click to switch the chat to a real language model (Groq or Google Gemini).
# The key is saved only in the .env file on this computer.
cd "$(dirname "$0")" || exit 1
[ -f .env ] || { echo "Run 'bash run.sh' once first."; exit 1; }

echo "Create a free API key at https://console.groq.com/keys (Groq)"
echo "or at https://aistudio.google.com/apikey (Google Gemini), and copy it."
read -r -s -p "Paste the key here (it stays hidden), then press Enter: " key
echo
if [[ "$key" =~ ^gsk_[A-Za-z0-9]+$ ]]; then
  url=https://api.groq.com/openai/v1; model=openai/gpt-oss-120b
elif [[ "$key" =~ ^(AIza|AQ\.)[A-Za-z0-9._-]+$ ]]; then
  url=https://generativelanguage.googleapis.com/v1beta/openai; model=gemini-3.8-flash
else
  echo "That does not look like a Groq or Gemini key. Nothing was changed."
  exit 1
fi

tmp=$(umask 077; mktemp .env.XXXXXX) || exit 1
grep -v -E '^LLM_(API_KEY|BASE_URL|MODEL)=' .env > "$tmp"
printf 'LLM_API_KEY=%s\nLLM_BASE_URL=%s\nLLM_MODEL=%s\n' "$key" "$url" "$model" >> "$tmp"
mv "$tmp" .env
echo "Key saved. Building and starting the app (a few minutes)..."
bash run.sh
