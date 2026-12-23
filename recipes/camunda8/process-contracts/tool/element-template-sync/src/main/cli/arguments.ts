/** Command line of the sync: `<bpmnDir> [--check]`. */
export interface SyncOptions {
  /** The models; the templates are read from every `.camunda/element-templates` folder below it. */
  bpmnDir: string;
  /** Write nothing, only report drift. */
  checkOnly: boolean;
}

export const USAGE = 'Usage: node src/main/main.ts <bpmnDir> [--check]';
const CHECK_FLAG = '--check';

/** The options, or undefined when the arguments do not match the usage. */
export function parseArguments(argv: readonly string[]): SyncOptions | undefined {
  const flags = argv.filter((argument) => argument.startsWith('--'));
  const [bpmnDir, ...rest] = argv.filter((argument) => !argument.startsWith('--'));
  const unknownFlags = flags.filter((flag) => flag !== CHECK_FLAG);
  if (!bpmnDir || rest.length > 0 || unknownFlags.length > 0) {
    return undefined;
  }
  return { bpmnDir, checkOnly: flags.includes(CHECK_FLAG) };
}
