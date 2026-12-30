/**
 * Parsed files cached by modification time and size. bpmnlint rules run synchronously and often (once per rule
 * and linted file), so the cross-file lookups re-read a file only when it changed; changes in the modeler take
 * effect immediately.
 */
import { readFileSync, statSync } from 'node:fs';

/** A file is parsed, missing, or present but not parseable (the reason is reported by the rules, never swallowed). */
export type CacheEntry<T> = { status: 'ok'; value: T } | { status: 'missing' } | { status: 'invalid'; reason: string };

export interface FileCache<T> {
  get(file: string): CacheEntry<T>;
}

interface CachedFile<T> {
  mtimeMs: number;
  size: number;
  entry: CacheEntry<T>;
}

/** A cache over files parsed with the given function; a throwing parse yields an "invalid" entry with its message. */
export function createFileCache<T>(parse: (text: string, file: string) => T): FileCache<T> {
  const cache = new Map<string, CachedFile<T>>();

  return {
    get(file) {
      const stat = statSync(file, { throwIfNoEntry: false });
      if (!stat) {
        cache.delete(file);
        return { status: 'missing' };
      }
      const cached = cache.get(file);
      if (cached && cached.mtimeMs === stat.mtimeMs && cached.size === stat.size) {
        return cached.entry;
      }
      const entry = parseEntry(readFileSync(file, 'utf8'), file, parse);
      cache.set(file, { mtimeMs: stat.mtimeMs, size: stat.size, entry });
      return entry;
    }
  };
}

function parseEntry<T>(text: string, file: string, parse: (text: string, file: string) => T): CacheEntry<T> {
  try {
    return { status: 'ok', value: parse(text, file) };
  } catch (error) {
    return { status: 'invalid', reason: error instanceof Error ? error.message : String(error) };
  }
}

/** A file that could not be parsed, for the rules to report. */
export interface InvalidFile {
  file: string;
  reason: string;
}
