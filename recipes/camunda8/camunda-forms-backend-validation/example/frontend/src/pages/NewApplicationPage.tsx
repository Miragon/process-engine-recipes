import { useEffect, useState, type ReactElement } from 'react';
import { api, type Form, type FormValues } from '../api/client.ts';
import { problemMessages } from '../api/problems.ts';
import { FormRenderer } from '../ui/FormRenderer.tsx';
import { Messages } from '../ui/Messages.tsx';

/** The start form of the leasing process; the backend checks it and starts the process. */
export function NewApplicationPage({ onStarted }: { onStarted: () => void }): ReactElement {
  const [form, setForm] = useState<Form>();
  const [errors, setErrors] = useState<string[]>([]);

  useEffect(() => {
    void api.GET('/api/applications/form').then(({ data, error, response }) => {
      if (data === undefined) {
        setErrors(problemMessages(error, response.status));
      } else {
        setForm(data);
      }
    });
  }, []);

  async function submit(values: FormValues): Promise<void> {
    const { data, error, response } = await api.POST('/api/applications', { body: values });
    if (data === undefined) {
      setErrors(problemMessages(error, response.status));
    } else {
      onStarted();
    }
  }

  return (
    <main className="page">
      <h1>New leasing application</h1>
      <Messages lines={errors} />
      {form !== undefined && (
        <FormRenderer schema={form.schema} data={form.data} onSubmit={(values) => void submit(values)} />
      )}
    </main>
  );
}
