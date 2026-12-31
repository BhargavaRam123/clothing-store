#!/usr/bin/env bash
# Browser tests against a separate, empty copy of the store that is deleted afterwards.
# Your own local data is not touched, but stop your local copy first: both use the same ports.
set -euo pipefail
cd "$(dirname "$0")/.."

export COMPOSE_PROJECT_NAME=clothing-store-e2e
export DB_SCHEMA=store # as in production
export STORE_SETUP_ADMIN_EMAIL=admin@example.com
STORE_SETUP_ADMIN_PASSWORD="e2e-$RANDOM-$RANDOM-$RANDOM-$RANDOM"
export STORE_SETUP_ADMIN_PASSWORD

trap 'docker compose --profile app down --volumes' EXIT
docker compose --profile app up --detach --build --wait --wait-timeout 120
docker compose --profile app run --rm -T \
  -e STORE_SETUP_ADMIN_EMAIL -e STORE_SETUP_ADMIN_PASSWORD backend
cd frontend
npx playwright test "$@"
