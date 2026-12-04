#!/usr/bin/env bash
# Lints the BPMN models of recipes, each against the .bpmnlintrc in its own folder.
# Usage: scripts/lint-bpmn.sh [recipes/<engine>/<problem> ...]   (no argument: every recipe)
# Models under src/test/ are test fixtures, not recipe models, and are skipped.
set -euo pipefail

repo_root=$(cd "$(dirname "$0")/.." && pwd)
toolchain="$repo_root/scripts/bpmnlint"
bpmnlint="$toolchain/node_modules/.bin/bpmnlint"

if [ ! -x "$bpmnlint" ]; then
  npm ci --prefix "$toolchain" --no-audit --no-fund --silent
fi

if [ $# -eq 0 ]; then
  set -- "$repo_root"/recipes/*/*/
fi

failed=0
for recipe in "$@"; do
  recipe_dir=$(cd "$repo_root" && cd "${recipe%/}" && pwd)
  models=$(find "$recipe_dir" -name '*.bpmn' \
    -not -path '*/src/test/*' -not -path '*/target/*' -not -path '*/build/*' -not -path '*/node_modules/*' | sort)
  [ -z "$models" ] && continue

  echo "Linting ${recipe_dir#"$repo_root"/}"
  if [ ! -f "$recipe_dir/.bpmnlintrc" ]; then
    echo "  missing .bpmnlintrc: every recipe with BPMN models lints them" >&2
    failed=1
    continue
  fi
  # bpmnlint loads plugins and moddle extensions from its working directory, so it runs in the toolchain.
  # shellcheck disable=SC2086 # one argument per model path
  (cd "$toolchain" && "$bpmnlint" --config "$recipe_dir/.bpmnlintrc" $models) || failed=1
done

exit $failed
