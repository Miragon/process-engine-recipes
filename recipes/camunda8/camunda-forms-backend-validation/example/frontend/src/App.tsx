import { useEffect, useState, type ReactElement } from 'react';
import { api, signOut, type CurrentUser, type TaskSummary } from './api/client.ts';
import { LoginPage } from './pages/LoginPage.tsx';
import { MyApplicationsPage } from './pages/MyApplicationsPage.tsx';
import { NewApplicationPage } from './pages/NewApplicationPage.tsx';
import { TaskFormPage } from './pages/TaskFormPage.tsx';
import { TaskListPage } from './pages/TaskListPage.tsx';

type View = { page: 'tasks' } | { page: 'task'; task: TaskSummary } | { page: 'apply' } | { page: 'applications' };

function startView(user: CurrentUser): View {
  return user.roles.includes('SALES') ? { page: 'applications' } : { page: 'tasks' };
}

export function App(): ReactElement {
  const [user, setUser] = useState<CurrentUser | null>();
  const [view, setView] = useState<View>({ page: 'tasks' });
  // The keys of the tasks this session completed: the task search lists them for a moment longer.
  const [completed, setCompleted] = useState<ReadonlySet<string>>(new Set());

  useEffect(() => {
    void api.GET('/api/me').then(({ data }) => {
      setUser(data ?? null);
      if (data !== undefined) {
        setView(startView(data));
      }
    });
  }, []);

  if (user === undefined) {
    return <main className="page">Loading...</main>;
  }
  if (user === null) {
    return (
      <LoginPage
        onSignedIn={(signedIn) => {
          setUser(signedIn);
          setView(startView(signedIn));
        }}
      />
    );
  }
  const sales = user.roles.includes('SALES');

  return (
    <>
      <header className="bar">
        <strong>MiraVelo leasing</strong>
        <nav aria-label="Main">
          <button type="button" className="link" onClick={() => setView({ page: 'tasks' })}>
            Tasks
          </button>
          {sales && (
            <>
              <button type="button" className="link" onClick={() => setView({ page: 'apply' })}>
                New application
              </button>
              <button type="button" className="link" onClick={() => setView({ page: 'applications' })}>
                My applications
              </button>
            </>
          )}
        </nav>
        <span className="user">
          {user.username} ({user.roles.length === 0 ? 'no role' : user.roles.join(', ')})
        </span>
        <button
          type="button"
          className="secondary"
          onClick={() => void signOut().then(() => setUser(null))}
        >
          Sign out
        </button>
      </header>
      {view.page === 'tasks' && (
        <TaskListPage completed={completed} onOpen={(task) => setView({ page: 'task', task })} />
      )}
      {view.page === 'task' && (
        <TaskFormPage
          key={view.task.key}
          task={view.task}
          onBack={() => setView({ page: 'tasks' })}
          onCompleted={(task) => {
            setCompleted((keys) => new Set([...keys, task.key]));
            setView({ page: 'tasks' });
          }}
        />
      )}
      {view.page === 'apply' && <NewApplicationPage onStarted={() => setView({ page: 'applications' })} />}
      {view.page === 'applications' && <MyApplicationsPage />}
    </>
  );
}
