/**
 * Applies a template to an element the way the modeler does when a new template version is applied: the version
 * and every hidden property through its binding. Editable properties belong to the user and stay untouched; only
 * an error expression that is missing or empty gets the default of the template.
 */
import type { ModdleElement } from 'bpmn-moddle';

import { SyncError } from '../utils/errors.ts';
import type { ModdleEditor } from '../bpmn/moddle-editor.ts';
import { ERROR_EXPRESSION_HEADER, type BindingType, type HiddenProperty, type Template } from './reader.ts';

/** Applies one hidden property; returns the label of the changed target, or undefined when nothing changed. */
type Applier = (editor: ModdleEditor, element: ModdleElement, property: HiddenProperty) => string | undefined;

function requireBindingField(property: HiddenProperty, field: 'name' | 'property' | 'key'): string {
  const value = property.binding[field];
  if (value === undefined) {
    throw new SyncError(`Binding ${property.binding.type} has no "${field}"`);
  }
  return value;
}

const APPLIERS: Record<BindingType, Applier> = {
  'zeebe:input': (editor, element, property) => {
    const name = requireBindingField(property, 'name');
    return editor.setInput(element, name, property.value) ? name : undefined;
  },
  'zeebe:taskDefinition': (editor, element, property) => {
    const field = requireBindingField(property, 'property');
    return editor.setTaskDefinition(element, field, property.value) ? `taskDefinition.${field}` : undefined;
  },
  'zeebe:taskHeader': (editor, element, property) => {
    const key = requireBindingField(property, 'key');
    return editor.setHeader(element, key, property.value) ? `header.${key}` : undefined;
  }
};

/** Returns the targets that actually changed (empty = the element was already in sync). */
export function applyTemplate(editor: ModdleEditor, element: ModdleElement, template: Template): string[] {
  const changed: string[] = [];

  // moddle returns the version as a number: compare numerically, otherwise it always counts as changed.
  if (Number(element.modelerTemplateVersion) !== template.version) {
    element.modelerTemplateVersion = template.version;
    changed.push('version');
  }

  for (const property of template.hiddenProperties) {
    const target = APPLIERS[property.binding.type](editor, element, property);
    if (target !== undefined) {
      changed.push(target);
    }
  }

  if (
    template.errorExpressionDefault !== undefined &&
    editor.setHeaderIfEmpty(element, ERROR_EXPRESSION_HEADER, template.errorExpressionDefault)
  ) {
    changed.push(`header.${ERROR_EXPRESSION_HEADER}`);
  }
  return changed;
}
