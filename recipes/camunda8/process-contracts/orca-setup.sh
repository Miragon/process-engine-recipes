#!/usr/bin/env bash
# Prepares a fresh worktree for this recipe: checks the tools, then fetches the Maven dependencies, Node with the npm
# packages of the lint plugin and the template sync, and the Camunda and connectors images of the process tests, so
# the first build starts without downloads.
# Orca runs it through the repository's orca.yaml when it creates a worktree. Running it again is harmless.
# It starts nothing: the process tests start their own Camunda and connectors containers on random ports.
set -uo pipefail

recipe_dir=$(cd "$(dirname "$0")" && pwd)
cd "$recipe_dir"

problems=()
command -v "${JAVA_HOME:+$JAVA_HOME/bin/}java" >/dev/null 2>&1 || problems+=("A JDK 21 is missing. Install it and set JAVA_HOME.")
command -v docker >/dev/null 2>&1 || problems+=("Docker or Podman is missing; the process tests start Camunda and its connectors in containers.")
command -v git >/dev/null 2>&1 || problems+=("git is missing; the build checks the generated files with git diff.")

if [ ${#problems[@]} -eq 0 ]; then
  echo "==> Generators, Maven dependencies, Node and npm packages"
  # initialize installs Node and runs npm ci; the generators (with their parent POM) are built so the bike leasing
  # application can resolve them.
  ./mvnw -B -q -DskipTests install -pl tool/openapi-template-generator,tool/worker-template-generator -am \
    || problems+=("./mvnw install of the generators failed; run it by hand to see why.")
  ./mvnw -B -q initialize -pl example/bike-leasing || problems+=("./mvnw initialize failed; run it by hand to see why.")
  echo "==> Camunda and connectors images of the process tests"
  pom=example/bike-leasing/pom.xml
  for image in \
    "camunda/camunda:$(sed -n 's|.*<camunda.version>\(.*\)</camunda.version>.*|\1|p' "$pom")" \
    "camunda/connectors-bundle:$(sed -n 's|.*<camunda-connectors.version>\(.*\)</camunda-connectors.version>.*|\1|p' "$pom")"; do
    docker pull --quiet "$image" >/dev/null || problems+=("docker pull $image failed.")
  done
fi

if [ ${#problems[@]} -gt 0 ]; then
  printf 'camunda8-process-contracts is not ready:\n'
  printf '  - %s\n' "${problems[@]}"
  exit 1
fi
cat <<'MESSAGE'
camunda8-process-contracts is ready. Build, lint and test it with:
  ./mvnw -B verify
MESSAGE
