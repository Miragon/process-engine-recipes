import { useEffect, useState, type ReactElement } from 'react';
import { api, type Form, type FormValues, type TaskSummary } from '../api/client.ts';
import { problemMessages } from '../api/problems.ts';
import { FormRenderer } from '../ui/FormRenderer.tsx';
import { Messages } from '../ui/Messages.tsx';

interface Props {
  task: TaskSummary;
  onCompleted: (task: TaskSummary) => void;
  onBack: () => void;
}

/** One task: its form as the backend serves it, submitted back as form-js produces it. */
export function TaskFormPage({ task, onCompleted, onBack }: Props): ReactElement {
  const [form, setForm] = useState<Form>();
  const [errors, setErrors] = useState<string[]>([]);
  const path = { params: { path: { taskKey: task.key } } };

  useEffect(() => {
    void api.GET('/api/tasks/{taskKey}/form', path).then(({ data, error, response }) => {
      if (data === undefined) {
        setErrors(problemMessages(error, response.status));
      } else {
        setForm(data);
      }
    });
  }, [task.key]);

  async function submit(values: FormValues): Promise<void> {
    const { error, response } = await api.POST('/api/tasks/{taskKey}/form', { ...path, body: values });
    if (response.ok) {
      onCompleted(task);
    } else {
      setErrors(problemMessages(error, response.status));
    }
  }

  return (
    <main className="page">
      <div className="heading">
        <h1>{task.name ?? 'Task'}</h1>
        <button type="button" className="secondary" onClick={onBack}>
          Back to the tasks
        </button>
      </div>
      <p className="meta">Process instance {task.processInstanceKey}</p>
      <Messages lines={errors} />
      {form !== undefined && (
        <FormRenderer schema={form.schema} data={form.data} onSubmit={(values) => void submit(values)} />
      )}
    </main>
  );
}
