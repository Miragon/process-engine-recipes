/** The sync over all BPMN files: apply every referenced template, collect the changes, write on request. */
import { readFileSync, writeFileSync } from 'node:fs';
import { basename } from 'node:path';

import { BpmnModdle, type ModdleElement } from 'bpmn-moddle';
import zeebe from 'zeebe-bpmn-moddle/resources/zeebe.json' with { type: 'json' };

import { ModdleEditor } from '../bpmn/moddle-editor.ts';
import type { SyncOptions } from '../cli/arguments.ts';
import { applyTemplate } from '../templates/apply.ts';
import { loadTemplates, type Template } from '../templates/reader.ts';
import { SyncError } from '../utils/errors.ts';
import { filesWithExtension } from '../utils/files.ts';
import type { SyncReport } from './report.ts';

function forEachFlowElement(container: ModdleElement, visit: (element: ModdleElement) => void): void {
  for (const element of container.flowElements ?? []) {
    visit(element);
    forEachFlowElement(element, visit); // recursive for sub processes
  }
}

/** The template an element references; a reference to an unknown template is an error, not a silent skip. */
function referencedTemplate(
  element: ModdleElement,
  templates: Map<string, Template>,
  file: string
): Template | undefined {
  if (!element.modelerTemplate) {
    return undefined;
  }
  const template = templates.get(element.modelerTemplate);
  if (!template) {
    throw new SyncError(
      `${basename(file)} [${element.id ?? ''}] references the unknown template "${element.modelerTemplate}"`
    );
  }
  return template;
}

/** Applies the templates to one file; returns the serialized XML when an element changed, otherwise undefined. */
async function syncFile(
  moddle: BpmnModdle,
  file: string,
  templates: Map<string, Template>,
  changes: string[]
): Promise<{ originalXml: string; xml: string | undefined }> {
  const originalXml = readFileSync(file, 'utf8');
  const { rootElement } = await moddle.fromXML(originalXml);
  const editor = new ModdleEditor(moddle);

  let elementsChanged = 0;
  for (const process of rootElement.rootElements ?? []) {
    forEachFlowElement(process, (element) => {
      const template = referencedTemplate(element, templates, file);
      if (!template) {
        return;
      }
      const changed = applyTemplate(editor, element, template);
      if (changed.length > 0) {
        elementsChanged++;
        changes.push(`${basename(file)} [${element.id ?? ''}]: ${changed.join(', ')}`);
      }
    });
  }
  if (elementsChanged === 0) {
    return { originalXml, xml: undefined };
  }
  const { xml } = await moddle.toXML(rootElement, { format: true });
  return { originalXml, xml };
}

export async function runSync(options: SyncOptions): Promise<SyncReport> {
  const moddle = new BpmnModdle({ zeebe });
  const templates = loadTemplates(options.bpmnDir);
  const report: SyncReport = { changes: [], changedFiles: [], written: !options.checkOnly };

  for (const file of filesWithExtension(options.bpmnDir, '.bpmn')) {
    const { originalXml, xml } = await syncFile(moddle, file, templates, report.changes);
    if (xml !== undefined && xml !== originalXml) {
      report.changedFiles.push(file);
      if (!options.checkOnly) {
        writeFileSync(file, xml);
      }
    }
  }
  return report;
}
