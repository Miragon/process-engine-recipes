#!/usr/bin/env bash
set -uo pipefail

recipe_dir=$(cd "$(dirname "$0")" && pwd)
cd "$recipe_dir"

problems=()
java_version=$(cat .java-version)
java_bin="${JAVA_HOME:+$JAVA_HOME/bin/}java"

if command -v "$java_bin" >/dev/null 2>&1; then
  found=$("$java_bin" -XshowSettings:properties -version 2>&1 | awk -F'= ' '/java.specification.version/ {print $2}')
  if [ "$found" != "$java_version" ]; then
    problems+=("JDK $java_version is needed, found $found. Point JAVA_HOME to a JDK $java_version.")
  fi
else
  problems+=("JDK $java_version is missing. Install it and set JAVA_HOME.")
fi
command -v docker >/dev/null 2>&1 || problems+=("Docker or Podman with Compose is missing; the tests and the local stack need it.")

if [ "${found:-}" = "$java_version" ]; then
  echo "==> Maven dependencies"
  ./mvnw -B -q -DskipTests install || problems+=("./mvnw install failed; run it by hand to see why.")
fi
if command -v docker >/dev/null 2>&1; then
  echo "==> Docker images of the stack"
  docker compose -f stack/docker-compose.yml pull --quiet || problems+=("docker compose pull failed.")
fi

if [ ${#problems[@]} -gt 0 ]; then
  printf 'cibseven-engine-sharding is not ready:\n'
  printf '  - %s\n' "${problems[@]}"
  exit 1
fi
cat <<'MESSAGE'
cibseven-engine-sharding is ready. Run the tests with ./mvnw -B verify, or start it with:
  docker compose -f stack/docker-compose.yml up -d --wait && ./mvnw spring-boot:run
MESSAGE
