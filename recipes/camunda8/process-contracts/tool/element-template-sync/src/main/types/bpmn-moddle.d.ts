// Minimal ambient declaration for bpmn-moddle: the package ships no types for its root export. Only what this tool
// uses is declared (element access, fromXML/toXML/create). Node executes the .ts through type stripping; this file
// only serves `tsc --noEmit`.
declare module 'bpmn-moddle' {
  /** A moddle element (business object). Dynamic by nature, so only the fields used here are typed. */
  export interface ModdleElement {
    readonly $type: string;
    $parent?: ModdleElement;
    id?: string;
    extensionElements?: ModdleElement;
    values?: ModdleElement[];
    inputParameters?: ModdleElement[];
    flowElements?: ModdleElement[];
    rootElements?: ModdleElement[];
    source?: string;
    target?: string;
    key?: string;
    value?: string;
    type?: string;
    retries?: string;
    processId?: string;
    modelerTemplate?: string;
    modelerTemplateVersion?: number | string;
  }

  export type ModdleAttributes = Record<string, string | number | boolean | ModdleElement[] | undefined>;

  export class BpmnModdle {
    constructor(packages?: Record<string, object>);
    create(type: string, attrs?: ModdleAttributes): ModdleElement;
    fromXML(xml: string): Promise<{ rootElement: ModdleElement }>;
    toXML(element: ModdleElement, options?: { format?: boolean }): Promise<{ xml: string }>;
  }
}
