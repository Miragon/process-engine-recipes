/** Failures of the sync that name the file or template involved; the CLI prints their message and exits with 2. */
export class SyncError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'SyncError';
  }
}
