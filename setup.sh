#!/bin/sh
# Asks for your site, creates .env with fresh secrets and starts Cues. Never overwrites an existing .env.
set -eu
cd "$(dirname "$0")"
if [ -f .env ]; then
  echo ".env already exists, so it was not changed."
else
  site=${1:-}
  if [ -z "$site" ]; then
    printf 'Your site, for example https://app.example.com [http://localhost:3000]: '
    read -r site || true
  fi
  site=${site:-http://localhost:3000}
  site=${site%/}
  if ! printf '%s' "$site" | grep -Eq '^https?://[A-Za-z0-9.-]+(:[0-9]+)?$'; then
    echo "That is not a site address. Use one like https://app.example.com, without a path." >&2
    exit 1
  fi
  secret() { head -c "$1" /dev/urandom | od -An -tx1 | tr -d ' \n'; }
  umask 077
  tr -d '\r' < .env.example | sed \
      -e "s/^CUES_DB_PASSWORD=\$/CUES_DB_PASSWORD=$(secret 24)/" \
      -e "s/^CUES_SIGNING_SECRET=\$/CUES_SIGNING_SECRET=$(secret 32)/" \
      -e "s/^CUES_SERVER_KEY=\$/CUES_SERVER_KEY=$(secret 24)/" \
      -e "s/^CUES_ADMIN_PASSWORD=\$/CUES_ADMIN_PASSWORD=$(secret 12)/" \
      -e "s|^CUES_ALLOWED_ORIGINS=\$|CUES_ALLOWED_ORIGINS=$site|" \
      > .env.tmp
  if ! grep -q '^CUES_SIGNING_SECRET=.\{64\}' .env.tmp; then
    rm -f .env.tmp
    echo "Could not fill in the secrets. Check that .env.example is unchanged." >&2
    exit 1
  fi
  mv .env.tmp .env
  echo "Created .env with fresh secrets for $site."
  echo "If you ever recreate it, run docker compose down -v first. That deletes stored data, but the database keeps its first password."
fi
docker compose up -d --build
echo "In about 20 seconds, open http://localhost:8080/support/setup.html to connect your site."
echo "Sign in as admin with CUES_ADMIN_PASSWORD from .env."
