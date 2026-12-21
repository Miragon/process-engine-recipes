/**
 * Edits of the Zeebe extension elements of a moddle element, each reporting whether it changed anything. New
 * elements are created through the moddle so that the serializer writes them like the modeler does.
 */
import type { BpmnModdle, ModdleElement } from 'bpmn-moddle';

import { SyncError } from '../utils/errors.ts';

type Attributes = Parameters<BpmnModdle['create']>[1];

export class ModdleEditor {
  private readonly moddle: BpmnModdle;

  // No parameter property: Node runs this file through type stripping, which does not support them.
  constructor(moddle: BpmnModdle) {
    this.moddle = moddle;
  }

  private child(parent: ModdleElement, type: string, attrs: Attributes): ModdleElement {
    const created = this.moddle.create(type, attrs);
    created.$parent = parent;
    return created;
  }

  /** The extension element of the given type below <bpmn:extensionElements>, created when missing. */
  private extensionChild(element: ModdleElement, type: string, initialAttrs: Attributes): ModdleElement {
    element.extensionElements ??= this.child(element, 'bpmn:ExtensionElements', { values: [] });
    const values = (element.extensionElements.values ??= []);
    let existing = values.find((value) => value.$type === type);
    if (!existing) {
      existing = this.child(element.extensionElements, type, initialAttrs);
      values.push(existing);
    }
    return existing;
  }

  setInput(element: ModdleElement, target: string, value: string): boolean {
    const io = this.extensionChild(element, 'zeebe:IoMapping', { inputParameters: [] });
    const inputs = (io.inputParameters ??= []);
    const input = inputs.find((candidate) => candidate.target === target);
    if (!input) {
      inputs.push(this.child(io, 'zeebe:Input', { source: value, target }));
      return true;
    }
    if (input.source === value) {
      return false;
    }
    input.source = value;
    return true;
  }

  setHeader(element: ModdleElement, key: string, value: string): boolean {
    const headers = this.extensionChild(element, 'zeebe:TaskHeaders', { values: [] });
    const list = (headers.values ??= []);
    const header = list.find((candidate) => candidate.key === key);
    if (!header) {
      list.push(this.child(headers, 'zeebe:Header', { key, value }));
      return true;
    }
    if (header.value === value) {
      return false;
    }
    header.value = value;
    return true;
  }

  /** Sets the header only when it is missing or empty; an existing value belongs to the modeler and stays. */
  setHeaderIfEmpty(element: ModdleElement, key: string, value: string): boolean {
    const existing = this.extensionChild(element, 'zeebe:TaskHeaders', { values: [] }).values?.find(
      (candidate) => candidate.key === key
    );
    if (existing?.value !== undefined && existing.value.trim() !== '') {
      return false;
    }
    return this.setHeader(element, key, value);
  }

  setTaskDefinition(element: ModdleElement, property: string, value: string): boolean {
    const taskDefinition = this.extensionChild(element, 'zeebe:TaskDefinition', {});
    if (property === 'type') {
      return replaceField(taskDefinition, 'type', value);
    }
    if (property === 'retries') {
      return replaceField(taskDefinition, 'retries', value);
    }
    throw new SyncError(`Unsupported taskDefinition binding: ${property}`);
  }
}

/** Sets a string field and reports whether it changed. */
function replaceField(element: ModdleElement, field: 'type' | 'retries', value: string): boolean {
  if (element[field] === value) {
    return false;
  }
  element[field] = value;
  return true;
}
