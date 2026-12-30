/** Input/output mappings, task headers and properties of a flow element, read from the Zeebe extension elements. */
import { extensions, getElements, getString, Type, type ModdleType } from './moddle';
import type { ModdleElement } from '../types';

export interface KeyValue {
  key: string;
  value: string;
}

/** Entries of every zeebe extension element of the container type, as key -> value from the two attributes. */
function keyValues(
  node: ModdleElement,
  containerType: ModdleType,
  listProperty: string,
  keyAttribute: string
): KeyValue[] {
  const result: KeyValue[] = [];
  for (const container of extensions(node, containerType)) {
    for (const entry of getElements(container, listProperty)) {
      const key = getString(entry, keyAttribute);
      if (key) {
        result.push({ key, value: getString(entry, 'value') ?? '' });
      }
    }
  }
  return result;
}

function mappings(
  node: ModdleElement,
  property: 'inputParameters' | 'outputParameters'
): Map<string, string | undefined> {
  const result = new Map<string, string | undefined>();
  for (const ioMapping of extensions(node, Type.IoMapping)) {
    for (const mapping of getElements(ioMapping, property)) {
      const target = getString(mapping, 'target');
      if (target) {
        result.set(target, getString(mapping, 'source'));
      }
    }
  }
  return result;
}

/** Input mappings (target -> source) of an element. */
export function inputMappings(node: ModdleElement): Map<string, string | undefined> {
  return mappings(node, 'inputParameters');
}

/** Output mappings (target -> source) of an element. */
export function outputMappings(node: ModdleElement): Map<string, string | undefined> {
  return mappings(node, 'outputParameters');
}

export function taskHeaders(node: ModdleElement): KeyValue[] {
  return keyValues(node, Type.TaskHeaders, 'values', 'key');
}

/** The value of one task header, or undefined when the element has no header with this key. */
export function taskHeader(node: ModdleElement, key: string): string | undefined {
  return taskHeaders(node).find((header) => header.key === key)?.value;
}

export function properties(node: ModdleElement): KeyValue[] {
  return keyValues(node, Type.Properties, 'properties', 'name');
}
