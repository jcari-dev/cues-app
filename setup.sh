#!/bin/sh
# Sets up and starts Cues. Run it again to start Cues and see the link and password.
# To skip the questions: ./setup.sh https://yoursite.com cues.yoursite.com
set -eu
cd "$(dirname "$0")"

stop() { echo "$1" >&2; exit 1; }
value() { tr -d '\r' < .env | sed -n "s/^$1=//p"; }

command -v docker > /dev/null || stop 'Install Docker first: https://docs.docker.com/get-docker/'
docker info > /dev/null 2>&1 || stop 'Start Docker, then run this again.'

if [ ! -f .env ]; then
  site=${1:-}
  domain=${2:-}
  if [ $# -eq 0 ]; then
    printf 'Your website (Enter to just try it here): '
    read -r site || true
    case $site in
      ''|localhost*|http://localhost*) ;;
      *) printf 'Address for Cues, like cues.yoursite.com: '; read -r domain || true ;;
    esac
  fi
  case $site in
    '') site=http://localhost:3000 ;;
    http://*|https://*) ;;
    localhost*) site=http://$site ;;
    *) site=https://$site ;;
  esac
  # Keep only the part a browser sends as the origin.
  site=$(printf '%s' "$site" | sed -E 's#^(https?://[^/]*).*#\1#')
  domain=$(printf '%s' "$domain" | sed -E 's#^https?://##; s#/.*##')
  printf '%s' "$site" | grep -Eq '^https?://[A-Za-z0-9.-]+(:[0-9]+)?$' || stop "Not a website address: $site"
  [ -z "$domain" ] || printf '%s' "$domain" | grep -Eq '^[A-Za-z0-9.-]+$' || stop "Not an address for Cues: $domain"
  secret() { head -c "$1" /dev/urandom | od -An -tx1 | tr -d ' \n'; }
  umask 077
  tr -d '\r' < .env.example | sed \
      -e "s/^CUES_DB_PASSWORD=\$/CUES_DB_PASSWORD=$(secret 24)/" \
      -e "s/^CUES_SIGNING_SECRET=\$/CUES_SIGNING_SECRET=$(secret 32)/" \
      -e "s/^CUES_SERVER_KEY=\$/CUES_SERVER_KEY=$(secret 24)/" \
      -e "s/^CUES_ADMIN_PASSWORD=\$/CUES_ADMIN_PASSWORD=$(secret 12)/" \
      -e "s|^CUES_ALLOWED_ORIGINS=\$|CUES_ALLOWED_ORIGINS=$site|" \
      -e "s/^CUES_DOMAIN=\$/CUES_DOMAIN=$domain/" \
      -e "s/^COMPOSE_PROFILES=\$/COMPOSE_PROFILES=${domain:+https}/" \
      > .env.tmp
  if ! grep -q '^CUES_SIGNING_SECRET=.\{64\}' .env.tmp; then
    rm -f .env.tmp
    stop 'Could not fill in the secrets. Check that .env.example is unchanged.'
  fi
  mv .env.tmp .env
fi

printf 'Starting, a minute or two the first time... '
if ! docker compose up -d --build --wait > setup.log 2>&1; then
  echo 'it did not start:'
  tail -n 5 setup.log >&2
  exit 1
fi
echo 'ready.'

domain=$(value CUES_DOMAIN)
url=${domain:+https://$domain}
url=${url:-http://localhost:8080}
if [ -n "$domain" ] && command -v curl > /dev/null; then
  tries=0
  until curl -fs -m 5 -o /dev/null "$url/healthz"; do
    tries=$((tries + 1))
    [ $tries -lt 10 ] || stop "$domain does not reach this server yet. Point it here, open ports 80 and 443, then run this again."
    sleep 3
  done
fi
printf '\n%s/support/setup.html\nName: %s\nPassword: %s\n' "$url" "$(value CUES_ADMIN_USER)" "$(value CUES_ADMIN_PASSWORD)"
