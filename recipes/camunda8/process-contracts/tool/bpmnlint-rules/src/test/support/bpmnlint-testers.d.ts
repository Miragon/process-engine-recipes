/**
 * Ambient types for the official bpmnlint test helpers. The package ships no .d.ts for these two entry points, so
 * they are typed minimally here. The moddle root is the bpmn:Definitions element the rules see. Ambient module
 * declarations cannot use top-level imports (the file would become a module), hence the import() types.
 */
declare module 'bpmnlint/lib/testers/helper.js' {
  export function createModdle(
    xml: string,
    moddleExtensions?: Record<string, object>
  ): Promise<{ root: import('../../main/types').ModdleElement }>;
}

declare module 'bpmnlint/lib/test-rule.js' {
  interface Report {
    id: string;
    message: string;
  }
  interface TestRuleOptions {
    moddleRoot: import('../../main/types').ModdleElement;
    rule: import('../../main/types').RuleImplementation;
  }
  const testRule: (options: TestRuleOptions) => Report[];
  export default testRule;
}
