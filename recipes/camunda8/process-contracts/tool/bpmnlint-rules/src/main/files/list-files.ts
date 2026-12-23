/** Recursive file listing for the cross-file lookups (BPMN files, forms, element templates). */
import { existsSync, readdirSync, statSync } from 'node:fs';
import { join } from 'node:path';

/** All files with the extension below the directory, sorted; empty when the directory does not exist. */
export function listFiles(dir: string, extension: string): string[] {
  if (!existsSync(dir)) {
    return [];
  }
  return readdirSync(dir, { recursive: true, encoding: 'utf8' })
    .filter((entry) => entry.endsWith(extension))
    .map((entry) => join(dir, entry))
    .sort();
}

/** All directories below the directory, relative to it, sorted; empty when the directory does not exist. */
export function listDirectories(dir: string): string[] {
  if (!existsSync(dir)) {
    return [];
  }
  return readdirSync(dir, { recursive: true, encoding: 'utf8' })
    .filter((entry) => isDirectory(join(dir, entry)))
    .sort();
}

export function isDirectory(path: string): boolean {
  return statSync(path, { throwIfNoEntry: false })?.isDirectory() ?? false;
}
