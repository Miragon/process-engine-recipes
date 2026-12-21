/** The result of a sync run and how it is printed. */
export interface SyncReport {
  /** One line per changed element: "<file> [<element id>]: <changed targets>". */
  changes: string[];
  /** Files whose serialized XML differs from the file on disk. */
  changedFiles: string[];
  written: boolean;
}

/** The lines of the report; the last line summarizes and, in check mode, says how to fix the drift. */
export function formatReport(report: SyncReport): string[] {
  const lines = report.changes.map((line) => `[element-template-sync] ${line}`);
  const summary = `${report.changes.length} element(s) in ${report.changedFiles.length} file(s)`;
  if (report.written) {
    lines.push(`[element-template-sync] ${summary} updated.`);
  } else if (report.changedFiles.length > 0) {
    lines.push(
      `[element-template-sync] ${summary} are out of sync with their templates. Run the reconcile and commit the result.`
    );
  } else {
    lines.push('[element-template-sync] all templates applied.');
  }
  return lines;
}

/** Whether the check found drift: the process exit code of the CI gate. */
export function hasDrift(report: SyncReport): boolean {
  return !report.written && report.changedFiles.length > 0;
}
