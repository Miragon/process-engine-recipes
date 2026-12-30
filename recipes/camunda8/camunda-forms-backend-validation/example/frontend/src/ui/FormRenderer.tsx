import { Form } from '@bpmn-io/form-js-viewer';
import '@bpmn-io/form-js-viewer/dist/assets/form-js.css';
import { useEffect, useRef, type ReactElement } from 'react';
import type { FormValues } from '../api/client.ts';

/** What form-js hands to a submit listener. */
interface SubmitEvent {
  data: FormValues;
  errors: Record<string, string[]>;
}

interface Props {
  schema: Record<string, unknown>;
  data: FormValues;
  onSubmit: (values: FormValues) => void;
}

/**
 * Renders any form-js schema with its data. It knows no field: the schema comes from the backend, the values go back
 * to it. It submits only what form-js itself accepts; the backend checks the contract again.
 */
export function FormRenderer({ schema, data, onSubmit }: Props): ReactElement {
  const container = useRef<HTMLDivElement>(null);
  const submit = useRef(onSubmit);

  // The latest callback without re-creating the form, which would lose what the user entered.
  useEffect(() => {
    submit.current = onSubmit;
  }, [onSubmit]);

  useEffect(() => {
    const form = new Form({ container: container.current });
    form.on('submit', (event: SubmitEvent) => {
      if (Object.keys(event.errors).length === 0) {
        submit.current(event.data);
      }
    });
    form.importSchema(schema, data).catch((error: unknown) => {
      container.current?.replaceChildren(`The form cannot be shown: ${String(error)}`);
    });
    return () => form.destroy();
  }, [schema, data]);

  return <div className="form" ref={container} />;
}
