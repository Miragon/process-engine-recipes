#!/usr/bin/env bash
# Prepares a fresh worktree for this recipe: checks the tools, then fetches the Maven and npm dependencies and the
# Docker images, so the first build, ./e2e.sh and `docker compose up` start without downloads.
# Orca runs it through the repository's orca.yaml when it creates a worktree. Running it again is harmless.
# It does not start the stack: parallel worktrees would compete for the same ports.
set -uo pipefail

recipe_dir=$(cd "$(dirname "$0")" && pwd)
cd "$recipe_dir"

problems=()
command -v "${JAVA_HOME:+$JAVA_HOME/bin/}java" >/dev/null 2>&1 || problems+=("A JDK 21 is missing. Install it and set JAVA_HOME.")
command -v docker >/dev/null 2>&1 || problems+=("Docker or Podman with Compose is missing; the process tests and the stack need it.")
command -v npm >/dev/null 2>&1 || problems+=("Node.js with npm is missing (only ./e2e.sh needs it; the build brings its own Node).")

if [ ${#problems[@]} -eq 0 ]; then
  echo "==> Maven dependencies, Node, the npm packages and a first build of the frontend"
  # Only the test that writes the OpenAPI spec: the frontend client is generated from it.
  ./mvnw -B -q package -Dtest=OpenApiSpecTest -Dsurefire.failIfNoSpecifiedTests=false \
    || problems+=("./mvnw package failed; run it by hand to see why.")
  echo "==> Playwright for ./e2e.sh"
  (cd example/e2e && npm ci --no-audit --no-fund --silent) || problems+=("npm ci in example/e2e failed.")
  echo "==> Docker images of the stack and the process tests"
  docker compose -f stack/docker-compose.yml pull --quiet || problems+=("docker compose pull failed.")
fi

if [ ${#problems[@]} -gt 0 ]; then
  printf 'camunda8-camunda-forms-backend-validation is not ready:\n'
  printf '  - %s\n' "${problems[@]}"
  exit 1
fi
cat <<'MESSAGE'
camunda8-camunda-forms-backend-validation is ready. Build and test it with ./mvnw -B verify, then start it with:
  docker compose -f stack/docker-compose.yml up -d --wait   # back office on http://localhost:3000
or run the end-to-end test with ./e2e.sh
MESSAGE
