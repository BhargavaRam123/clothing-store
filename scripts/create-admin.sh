#!/usr/bin/env bash
# Creates the first admin in an online database, from your own computer. It works once per database.
# Secrets are typed in, never shown, and never saved. Run it in Git Bash with Docker running.
set -euo pipefail
cd "$(dirname "$0")/.."

ask() { [ -n "${!1:-}" ] || read -rp "$2: " "$1"; export "${1?}"; }
ask_secret() { [ -n "${!1:-}" ] || { read -rsp "$2 (not shown): " "$1"; echo; }; export "${1?}"; }

# Database settings come from this private file if it exists. Only you should be able to read it.
settings="${STORE_SETTINGS:-$HOME/.clothing-store/production.env}"
if [ -z "${DB_URL:-}" ] && [ -f "$settings" ]; then
  for name in DB_URL DB_USERNAME DB_PASSWORD; do
    declare -x "$name=$(tr -d '\r' < "$settings" | sed -n "s/^$name=//p")"
  done
fi
if [ -z "${DB_URL:-}" ]; then
  ask DB_HOST "Database host (Supabase session pooler)"
  export DB_URL="jdbc:postgresql://$DB_HOST:${DB_PORT:-5432}/postgres?sslmode=${DB_SSLMODE:-require}"
fi
ask DB_USERNAME "Database user (looks like postgres.abcdefgh)"
ask_secret DB_PASSWORD "Database password"
ask STORE_SETUP_ADMIN_EMAIL "Email for your admin account"
ask_secret STORE_SETUP_ADMIN_PASSWORD "New password for your admin account, 12 characters or more"
export DB_SCHEMA=store

echo "Building the app. The first time takes a few minutes."
docker build --quiet --tag clothing-store . > /dev/null
if output=$(docker run --rm \
  -e DB_URL -e DB_USERNAME -e DB_PASSWORD -e DB_SCHEMA \
  -e STORE_SETUP_ADMIN_EMAIL -e STORE_SETUP_ADMIN_PASSWORD \
  -e STORE_IMAGES_BUCKET=unused -e STORE_IMAGES_REGION=unused \
  clothing-store 2>&1); then
  echo "Done. You can now log in as $STORE_SETUP_ADMIN_EMAIL."
else
  echo "That did not work:" >&2
  grep -oE 'An admin already exists.*|RegisterRequest.*|password authentication failed.*|Connection to .* refused|UnknownHostException.*|admin\.[a-zA-Z]+: .*|(email|password): .*' <<< "$output" |
    tail -n 2 >&2 || tail -n 15 <<< "$output" >&2
  exit 1
fi
