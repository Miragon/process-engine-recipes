import { useState, type FormEvent, type ReactElement } from 'react';
import { signIn, type CurrentUser } from '../api/client.ts';
import { Messages } from '../ui/Messages.tsx';

export function LoginPage({ onSignedIn }: { onSignedIn: (user: CurrentUser) => void }): ReactElement {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [failed, setFailed] = useState(false);

  async function submit(event: FormEvent): Promise<void> {
    event.preventDefault();
    const user = await signIn(username, password);
    if (user === undefined) {
      setFailed(true);
    } else {
      onSignedIn(user);
    }
  }

  return (
    <main className="page narrow">
      <h1>Sign in</h1>
      <form className="login" onSubmit={(event) => void submit(event)}>
        <label>
          User
          <input value={username} onChange={(event) => setUsername(event.target.value)} autoComplete="username" />
        </label>
        <label>
          Password
          <input
            type="password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            autoComplete="current-password"
          />
        </label>
        <button type="submit">Sign in</button>
      </form>
      <Messages lines={failed ? ['Unknown user or wrong password.'] : []} />
      <p className="hint">Demo users: sarah (sales), carl (credit officer), nina (no role). The password is the user name.</p>
    </main>
  );
}
