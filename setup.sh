#!/bin/sh
# Creates .env from .env.example with fresh secrets, so the first `docker compose up` works.
# Never overwrites an existing .env.
set -eu
cd "$(dirname "$0")"
if [ -f .env ]; then
  echo ".env already exists, so nothing was changed."
  exit 0
fi
secret() { head -c "$1" /dev/urandom | od -An -tx1 | tr -d ' \n'; }
umask 077
tr -d '\r' < .env.example | sed \
    -e "s/^CUES_DB_PASSWORD=\$/CUES_DB_PASSWORD=$(secret 24)/" \
    -e "s/^CUES_SIGNING_SECRET=\$/CUES_SIGNING_SECRET=$(secret 32)/" \
    -e "s/^CUES_SERVER_KEY=\$/CUES_SERVER_KEY=$(secret 24)/" \
    -e "s/^CUES_ADMIN_PASSWORD=\$/CUES_ADMIN_PASSWORD=$(secret 12)/" \
    > .env.tmp
if ! grep -q '^CUES_SIGNING_SECRET=.\{64\}' .env.tmp; then
  rm -f .env.tmp
  echo "Could not fill in the secrets. Check that .env.example is unchanged." >&2
  exit 1
fi
mv .env.tmp .env
echo "Created .env with fresh secrets. The support sign-in is admin with CUES_ADMIN_PASSWORD from .env."
echo "Next: put your site in CUES_ALLOWED_ORIGINS in .env, then run: docker compose up -d --build"
echo "If you ever recreate .env, run docker compose down -v first. That deletes stored data, but the database keeps its first password."
