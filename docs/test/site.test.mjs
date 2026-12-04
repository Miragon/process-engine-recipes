// Smoke test of the built site: run `npm run build` first.
import assert from 'node:assert/strict';
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { test } from 'node:test';

const dist = new URL('../.vitepress/dist/', import.meta.url).pathname;
const base = process.env.DOCS_BASE ?? '/';

const htmlFiles = (dir) =>
  readdirSync(dir, { withFileTypes: true }).flatMap((entry) =>
    entry.isDirectory() ? htmlFiles(join(dir, entry.name)) : entry.name.endsWith('.html') ? [join(dir, entry.name)] : [],
  );
const page = (path) => readFileSync(join(dist, path), 'utf8');
const hrefs = (html) => [...html.matchAll(/href="([^"]+)"/g)].map(([, href]) => href);
const builtFile = (href) => {
  const path = href.slice(base.length).split('#')[0];
  return join(dist, path === '' ? 'index.html' : `${path}.html`);
};

test('the site is built', () => {
  assert.ok(existsSync(join(dist, 'index.html')), 'run `npm run build` before `npm test`');
});

test('every navigation and sidebar entry leads to a built page', () => {
  const navigation = page('index.html').match(/<header[\s\S]*?<\/header>|<aside[\s\S]*?<\/aside>/g).join('');
  const internal = hrefs(navigation).filter((href) => href.startsWith(base) && !href.includes('/assets/'));

  assert.ok(internal.length >= 5, `expected the sidebar entries, found ${internal.length} links`);
  for (const href of internal) {
    assert.ok(existsSync(builtFile(href)), `${href} has no built page`);
  }
});

test('no link leaves the site with a relative path', () => {
  for (const file of htmlFiles(dist)) {
    const escaping = hrefs(readFileSync(file, 'utf8')).filter((href) => /(^|\/)\.\.\/(recipes|README|RECIPE_TEMPLATE)/.test(href));
    assert.deepEqual(escaping, [], `${file} links outside docs/ without going to GitHub`);
  }
});

test('every recipe is in the index', () => {
  const recipes = new URL('../../recipes/', import.meta.url).pathname;
  const index = page('index.html');
  for (const engine of readdirSync(recipes)) {
    for (const problem of readdirSync(join(recipes, engine))) {
      assert.ok(index.includes(`recipes/${engine}/${problem}/README.md`), `recipes/${engine}/${problem} is missing in docs/README.md`);
    }
  }
});
