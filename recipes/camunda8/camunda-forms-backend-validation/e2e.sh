#!/usr/bin/env bash
# End-to-end test: builds the recipe, starts the stack (Camunda, backend, nginx with the frontend on :3000) and plays
# the back office in Chromium with one browser context per user. KEEP_STACK=1 leaves the stack running afterwards;
# UPDATE_SCREENSHOT=1 refreshes the pictures in images/ (see SCREENSHOTS in example/e2e/test/back-office.ts).
set -euo pipefail

recipe_dir=$(cd "$(dirname "$0")" && pwd)
cd "$recipe_dir"

compose() {
  docker compose -f "$recipe_dir/stack/docker-compose.yml" "$@"
}

cleanup() {
  status=$?
  if [ "$status" -ne 0 ]; then
    compose logs --no-color > "$recipe_dir/example/e2e/stack.log" 2>&1 || true
    echo "The stack logs are in $recipe_dir/example/e2e/stack.log"
  fi
  [ -n "${KEEP_STACK:-}" ] || compose down -v
  exit "$status"
}

# The jar and the frontend. The frontend client is generated from the spec OpenApiSpecTest writes, so that test runs;
# the other tests are the job of ./mvnw -B verify.
./mvnw -B -q package -Dtest=OpenApiSpecTest -Dsurefire.failIfNoSpecifiedTests=false
trap cleanup EXIT
compose up -d --wait --wait-timeout 300

cd example/e2e
npm ci --no-audit --no-fund
# Only CI installs Chromium's system packages too, which needs root.
npx playwright install ${CI:+--with-deps} chromium
npx playwright test
