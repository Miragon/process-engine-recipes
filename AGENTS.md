# AGENTS.md

Recipes are grouped by engine in `recipes/<engine>/<problem>/`, for example `recipes/camunda7/cockpit-sso/`. Each recipe folder is a self-contained project: open that folder and follow its `AGENTS.md`. Nothing is shared between recipes.

A recipe solves one problem, builds on its own, has an automated proof and states the tested engine version. Its `name` is `<engine>-<problem>` and it contains `recipe.yaml` (`name`, `problem`, `engine`, `language`, `java`, `build`), `README.md`, `AGENTS.md` and optionally `e2e.sh` and `orca-setup.sh` (see `CONTRIBUTING.md`). The `README.md` follows [`RECIPE_TEMPLATE.md`](RECIPE_TEMPLATE.md): same headings, same order.

Adding a recipe also means running `scripts/generate-idea-config.sh`, adding its row to the root `README.md` and to the problem index in `docs/README.md` and its isolated blocks to `.github/dependabot.yml`, labelled `recipe:<name>`. Add yourself to `.github/CODEOWNERS` as owner of that recipe's path only. List paths that CI does not exercise in `dependabot-automerge.yml`, so they stay manual. Use Conventional Commits, scoped to the recipe.

`docs/` holds the code-free background: a problem index, one page per recipe in `docs/concepts/` (problem, why engines behave that way, the chosen approach, alternatives and trade-offs), an FAQ and the sources. Foundations and the glossary live in process-engine-blueprints; link to them instead of repeating them. Build and test with `cd docs && npm ci && npm run build && npm test`.
