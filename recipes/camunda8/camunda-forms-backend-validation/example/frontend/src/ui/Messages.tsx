import type { ReactElement } from 'react';

/** The messages of a failed request, announced to screen readers. */
export function Messages({ lines }: { lines: string[] }): ReactElement | null {
  if (lines.length === 0) {
    return null;
  }
  return (
    <div role="alert" className="alert">
      <ul>
        {lines.map((line) => (
          <li key={line}>{line}</li>
        ))}
      </ul>
    </div>
  );
}
