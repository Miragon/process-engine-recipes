import { existsSync, readdirSync, statSync } from 'node:fs';
import { extname, join } from 'node:path';

/** All files with the extension below the directory, recursively, sorted. */
export function filesWithExtension(dir: string, extension: string): string[] {
  const files: string[] = [];
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    const path = join(dir, entry.name);
    if (entry.isDirectory()) {
      files.push(...filesWithExtension(path, extension));
    } else if (extname(entry.name) === extension) {
      files.push(path);
    }
  }
  return files.sort();
}

/** The folder the modeler reads element templates from, next to the models. */
export const TEMPLATES_DIR = join('.camunda', 'element-templates');

/**
 * Every `.camunda/element-templates` folder in the directory and its subdirectories, sorted: the templates next to
 * each model, the same folders the modeler collects for a diagram.
 */
export function templateDirs(dir: string): string[] {
  const dirs: string[] = [];
  const candidate = join(dir, TEMPLATES_DIR);
  if (existsSync(candidate) && statSync(candidate).isDirectory()) {
    dirs.push(candidate);
  }
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    if (entry.isDirectory() && entry.name !== '.camunda') {
      dirs.push(...templateDirs(join(dir, entry.name)));
    }
  }
  return dirs.sort();
}
