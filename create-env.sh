#!/bin/bash
# Creates .env with private settings for this computer. Used by run.sh and deploy.sh; safe to run again.
cd "$(dirname "$0")" || exit 1

# First run only: create private settings for this computer.
if [ ! -f .env ]; then
  (umask 077; {
    echo "ADMIN_EMAIL=admin@fitconnect.local"
    echo "ADMIN_PASSWORD=$(openssl rand -hex 8)"
    echo "JWT_SECRET=$(openssl rand -hex 32)"
    echo "# Optional. Fill these in yourself, then run this script again."
    echo "RAZORPAY_KEY_ID="
    echo "RAZORPAY_KEY_SECRET="
    echo "LLM_API_KEY="
    echo "LLM_MODEL="
    echo "MAIL_USERNAME="
    echo "MAIL_PASSWORD="
  } > .env)
  echo "Created .env with your admin login."
fi

# A private database and Redis password for this computer, added once.
for key in DB_PASSWORD REDIS_PASSWORD; do
  grep -q "^$key=." .env || printf '\n%s=%s\n' "$key" "$(openssl rand -hex 24)" >> .env
done
