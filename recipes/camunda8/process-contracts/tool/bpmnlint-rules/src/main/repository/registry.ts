/**
 * Process registry: the signatures of all BPMN processes below a directory, the basis for cross-file checks (call
 * activity against the called process). Files are read synchronously with the tag scanner and cached per file, so
 * a refresh per lint run is cheap and changes in the modeler take effect immediately. The convention the extractor
 * implements is stated in model/convention.ts.
 */
import { createFileCache } from '../files/file-cache';
import { listFiles } from '../files/list-files';
import { NON_RESULT_END_EVENT_DEFINITIONS, xmlLocalName } from '../model/convention';
import { identityVariable } from '../feel/analyze';
import { scanXml, type XmlTag } from './xml-scanner';

export interface ProcessSignature {
  processId: string;
  name: string;
  file: string;
  /** At least one top-level start event carries a zeebe:ioMapping. */
  hasSignature: boolean;
  /** Declared inputs (union over all top-level start events). */
  inputs: string[];
  /** Declared outputs (union over all top-level none end events). */
  outputs: string[];
}

/** Tag paths (local names from the root) the extractor reacts to. */
const PROCESS = ['definitions', 'process'] as const;
const START_EVENT = [...PROCESS, 'startevent'] as const;
const START_OUTPUT = [...START_EVENT, 'extensionelements', 'iomapping', 'output'] as const;
const START_IO_MAPPING = [...START_EVENT, 'extensionelements', 'iomapping'] as const;
const END_EVENT = [...PROCESS, 'endevent'] as const;
const END_OUTPUT = [...END_EVENT, 'extensionelements', 'iomapping', 'output'] as const;
const NON_RESULT_END_EVENT_TAGS = NON_RESULT_END_EVENT_DEFINITIONS.map(xmlLocalName);

/** Walks the tags of one BPMN file and collects the signature of every top-level process. */
class SignatureExtractor {
  readonly processes: ProcessSignature[] = [];
  private readonly path: string[] = [];
  private current: ProcessSignature | undefined;
  /** Outputs of the currently open top-level end event; discarded when it turns out to be an error/terminate end event. */
  private endEventOutputs: string[] | undefined;

  constructor(private readonly file: string) {}

  private at(expected: readonly string[]): boolean {
    return expected.length === this.path.length && expected.every((name, index) => this.path[index] === name);
  }

  openTag(tag: XmlTag): void {
    this.path.push(tag.localName);
    if (this.at(PROCESS)) {
      this.current = {
        processId: tag.attrs['id'] ?? '',
        name: tag.attrs['name'] ?? '',
        file: this.file,
        hasSignature: false,
        inputs: [],
        outputs: []
      };
      this.processes.push(this.current);
    }
    if (this.current) {
      this.openStartEventTag(this.current, tag);
      this.openEndEventTag(tag);
    }
  }

  private openStartEventTag(process: ProcessSignature, tag: XmlTag): void {
    if (this.at(START_IO_MAPPING)) {
      process.hasSignature = true;
    }
    if (this.at(START_OUTPUT)) {
      const target = tag.attrs['target'];
      if (target && identityVariable(tag.attrs['source']) === target && !process.inputs.includes(target)) {
        process.inputs.push(target);
      }
    }
  }

  private openEndEventTag(tag: XmlTag): void {
    if (this.at(END_EVENT)) {
      this.endEventOutputs = [];
    }
    if (this.endEventOutputs && this.at(END_OUTPUT)) {
      const target = tag.attrs['target'];
      if (target) {
        this.endEventOutputs.push(target);
      }
    }
    if (
      this.endEventOutputs &&
      this.at([...END_EVENT, tag.localName]) &&
      NON_RESULT_END_EVENT_TAGS.includes(tag.localName)
    ) {
      this.endEventOutputs = undefined;
    }
  }

  closeTag(): void {
    if (this.at(END_EVENT) && this.current) {
      for (const target of this.endEventOutputs ?? []) {
        if (!this.current.outputs.includes(target)) {
          this.current.outputs.push(target);
        }
      }
      this.endEventOutputs = undefined;
    }
    if (this.at(PROCESS)) {
      this.current = undefined;
    }
    this.path.pop();
  }
}

/** Signatures of all processes in a BPMN file (from the XML text). */
export function extractSignatures(xml: string, file: string): ProcessSignature[] {
  const extractor = new SignatureExtractor(file);
  scanXml(xml, {
    openTag: (tag) => extractor.openTag(tag),
    closeTag: () => extractor.closeTag()
  });
  return extractor.processes;
}

const signatureFiles = createFileCache<ProcessSignature[]>(extractSignatures);

/** Registry over all *.bpmn files below a directory. */
export class ProcessRegistry {
  private readonly byId = new Map<string, ProcessSignature>();
  /** Moddle roots (bpmn:Definitions) that already triggered a refresh in this run. */
  private readonly refreshedFor = new WeakSet<object>();
  private loaded = false;

  constructor(readonly bpmnDir: string) {}

  /**
   * Refresh once per linted file: bpmnlint passes the same moddle root to all rules, so several rules trigger only
   * one directory scan per file.
   */
  refreshFor(root: object): void {
    if (this.refreshedFor.has(root)) {
      return;
    }
    this.refreshedFor.add(root);
    this.refresh();
  }

  /** Safety net for callers that never saw the definitions: load once. */
  ensureLoaded(): void {
    if (!this.loaded) {
      this.refresh();
    }
  }

  /** Rebuild the index from the files currently in the directory (changed files are re-read by the cache). */
  refresh(): void {
    this.loaded = true;
    this.byId.clear();
    for (const file of listFiles(this.bpmnDir, '.bpmn')) {
      const entry = signatureFiles.get(file);
      if (entry.status !== 'ok') {
        continue;
      }
      for (const signature of entry.value) {
        if (signature.processId !== '' && !this.byId.has(signature.processId)) {
          this.byId.set(signature.processId, signature);
        }
      }
    }
  }

  get(processId: string): ProcessSignature | undefined {
    return this.byId.get(processId);
  }
}

const registries = new Map<string, ProcessRegistry>();

/** Shared registry per directory (the cache survives across lint runs). */
export function getRegistry(bpmnDir: string): ProcessRegistry {
  let registry = registries.get(bpmnDir);
  if (!registry) {
    registry = new ProcessRegistry(bpmnDir);
    registries.set(bpmnDir, registry);
  }
  return registry;
}
