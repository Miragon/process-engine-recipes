import { useEffect, useState, type ReactElement } from 'react';
import { api, type TaskSummary } from '../api/client.ts';
import { problemMessages } from '../api/problems.ts';
import { Messages } from '../ui/Messages.tsx';

/** The tasks the engine still lists, without those this session completed: the task search lags behind a completion. */
export function openTasks(tasks: TaskSummary[], completed: ReadonlySet<string>): TaskSummary[] {
  return tasks.filter((task) => !completed.has(task.key));
}

interface Props {
  completed: ReadonlySet<string>;
  onOpen: (task: TaskSummary) => void;
}

export function TaskListPage({ completed, onOpen }: Props): ReactElement {
  const [tasks, setTasks] = useState<TaskSummary[]>();
  const [errors, setErrors] = useState<string[]>([]);

  async function load(): Promise<void> {
    const { data, error, response } = await api.GET('/api/tasks');
    if (data === undefined) {
      setErrors(problemMessages(error, response.status));
    } else {
      setTasks(openTasks(data, completed));
      setErrors([]);
    }
  }

  useEffect(() => {
    void load();
  }, []);

  return (
    <main className="page">
      <div className="heading">
        <h1>Tasks</h1>
        <button type="button" className="secondary" onClick={() => void load()}>
          Refresh
        </button>
      </div>
      <Messages lines={errors} />
      {tasks?.length === 0 && <p>No open tasks for your roles.</p>}
      {tasks !== undefined && tasks.length > 0 && (
        <table>
          <thead>
            <tr>
              <th>Task</th>
              <th>Process instance</th>
              <th>Created</th>
              <th aria-label="Actions" />
            </tr>
          </thead>
          <tbody>
            {tasks.map((task) => (
              <tr key={task.key}>
                <td>{task.name ?? task.key}</td>
                <td>{task.processInstanceKey}</td>
                <td>{new Date(task.createdAt).toLocaleString('en-GB')}</td>
                <td>
                  <button type="button" onClick={() => onOpen(task)}>
                    Open
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </main>
  );
}
