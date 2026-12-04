#!/usr/bin/env bash
set -euo pipefail

recipe_dir=$(cd "$(dirname "$0")" && pwd)
cd "$recipe_dir"

compose() {
  docker compose -f "$recipe_dir/stack/docker-compose.yml" "$@"
}

retry() {
  for _ in $(seq 1 60); do
    if "$@"; then return 0; fi
    sleep 1
  done
  echo "Timed out: $*"
  return 1
}

instances() {
  compose exec -T postgres psql -U miravelo -d "$1" -tAc \
    "select count(*) from $2.act_hi_procinst where business_key_ = '$3' $4"
}

status_of() {
  curl -s -o /dev/null -w '%{http_code}' -X POST "$@"
}

expect_status() {
  local expected=$1
  shift
  local actual
  actual=$(status_of "$@")
  [ "$actual" = "$expected" ] || { echo "Expected $expected, got $actual for $*"; exit 1; }
}

location_of() {
  case "$1" in
    engine-db) echo "engine public" ;;
    shard-schemas) echo "engines $2" ;;
    shard-databases) echo "engine_$2 public" ;;
  esac
}

cleanup() {
  status=$?
  [ -z "${app_pid:-}" ] || kill "$app_pid" 2>/dev/null || true
  [ "$status" -eq 0 ] || tail -n 200 target/app.log || true
  compose down -v
  exit "$status"
}

./mvnw -B -q package -DskipTests
git diff --exit-code -- src/main/java \
  || { echo "The generated Process API differs from the committed one. Commit the regenerated files."; exit 1; }

trap cleanup EXIT
compose up -d --wait --wait-timeout 120

for profile in engine-db shard-schemas shard-databases; do
  echo "==> Profile $profile"
  java -jar target/engine-sharding-1.0-SNAPSHOT.jar --spring.profiles.active="$profile" > target/app.log 2>&1 &
  app_pid=$!
  retry curl -fs -o /dev/null localhost:8080/engine-rest/engine

  for region in north south west; do
    id=$(curl -fs -H 'Content-Type: application/json' \
      -d "{\"customerName\":\"E2E\",\"region\":\"${region^^}\"}" localhost:8080/applications)
    retry curl -fs -o /dev/null -X POST "localhost:8080/applications/$id/approval"
    retry curl -fs -o /dev/null -X POST "localhost:8080/applications/$id/delivery"
    expect_status 409 "localhost:8080/applications/$id/delivery"

    read -r owner_db owner_schema <<< "$(location_of "$profile" "$region")"
    [ "$(instances "$owner_db" "$owner_schema" "$id" 'and end_time_ is not null')" = 1 ] \
      || { echo "$profile: $id is not finished in $owner_db.$owner_schema"; exit 1; }
    for other in north south west; do
      read -r db schema <<< "$(location_of "$profile" "$other")"
      [ "$db.$schema" = "$owner_db.$owner_schema" ] && continue
      [ "$(instances "$db" "$schema" "$id" '')" = 0 ] || { echo "$profile: $id leaked into $db.$schema"; exit 1; }
    done
    echo "    $region: $id finished in $owner_db.$owner_schema only"
  done

  expect_status 404 localhost:8080/applications/APP-unknown/approval
  expect_status 400 -H 'Content-Type: application/json' -d '{"customerName":"E2E"}' localhost:8080/applications

  kill "$app_pid"
  wait "$app_pid" || true
  app_pid=
done
echo "All profiles routed every region to its shard."
