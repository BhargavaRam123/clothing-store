#!/usr/bin/env bash
# Publishes the products in samples/ to the online shop, from your own computer. Products whose name is
# already in use are skipped. Needs Docker, and the private settings file described in docs/hosting.md.
set -euo pipefail
cd "$(dirname "$0")/.."

settings="${STORE_SETTINGS:-$HOME/.clothing-store/production.env}"
[ -f "$settings" ] || { echo "Settings file not found: $settings" >&2; exit 1; }
names=(DB_URL DB_USERNAME DB_PASSWORD STORE_IMAGES_ENDPOINT STORE_IMAGES_REGION STORE_IMAGES_ACCESS_KEY STORE_IMAGES_SECRET_KEY)
options=()
for name in "${names[@]}"; do
  declare -x "$name=$(tr -d '\r' < "$settings" | sed -n "s/^$name=//p")"
  [ -n "${!name}" ] || { echo "$name is missing in $settings" >&2; exit 1; }
  options+=(-e "$name") # Passed by name, so the values never appear in the list of running programs.
done

echo "Building the app. The first time takes a few minutes."
docker build --quiet --tag clothing-store . > /dev/null
# Git Bash on Windows would otherwise rewrite the folder paths.
export MSYS_NO_PATHCONV=1
folder="$(pwd -W 2> /dev/null || pwd)/samples"
if output=$(docker run --rm "${options[@]}" -e DB_SCHEMA=store -e STORE_IMAGES_BUCKET=product-images \
  -e STORE_SETUP_SAMPLES_FOLDER=/samples -v "$folder:/samples:ro" clothing-store 2>&1); then
  grep -o 'Sample products added.*' <<< "$output"
else
  echo "That did not work:" >&2
  tail -n 15 <<< "$output" >&2
  exit 1
fi
