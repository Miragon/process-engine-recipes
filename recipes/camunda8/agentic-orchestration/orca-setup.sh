#!/usr/bin/env bash
# Prepares a fresh worktree for this recipe: checks the tools, then fetches the Maven dependencies and the Camunda
# image, so the first build and `docker compose up` start without downloads.
# Orca runs it through the repository's orca.yaml when it creates a worktree. Running it again is harmless.
# It does not start the stack: parallel worktrees would compete for the same ports.
set -uo pipefail

recipe_dir=$(cd "$(dirname "$0")" && pwd)
cd "$recipe_dir"

problems=()
command -v "${JAVA_HOME:+$JAVA_HOME/bin/}java" >/dev/null 2>&1 || problems+=("A JDK 21 is missing. Install it and set JAVA_HOME.")
command -v docker >/dev/null 2>&1 || problems+=("Docker or Podman with Compose is missing; the process tests and the stack need it.")

if [ ${#problems[@]} -eq 0 ]; then
  echo "==> Maven dependencies"
  ./mvnw -B -q dependency:go-offline || problems+=("./mvnw dependency:go-offline failed; run it by hand to see why.")
  echo "==> Docker image of the stack and the process tests"
  docker compose -f stack/docker-compose.yml pull --quiet || problems+=("docker compose pull failed.")
fi

if [ ${#problems[@]} -gt 0 ]; then
  printf 'camunda8-agentic-orchestration is not ready:\n'
  printf '  - %s\n' "${problems[@]}"
  exit 1
fi
cat <<'MESSAGE'
camunda8-agentic-orchestration is ready. Build and test it with ./mvnw -B verify, or start it with:
  docker compose -f stack/docker-compose.yml up -d --wait && ./mvnw spring-boot:run
MESSAGE
