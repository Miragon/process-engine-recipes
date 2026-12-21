import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, test, vi } from 'vitest';
import type { JsonFormsView, Task } from '../api/types';
import { chooseUser } from '../session';
import { ToastProvider } from '../ui/Toasts';
import { completionSettled } from './completions';
import { TaskWork } from './TaskWork';

const TASK: Task = {
  userTaskKey: '2251799813685337',
  processInstanceKey: '2251799813685301',
  processDefinitionId: 'payment',
  processDefinitionVersion: 1,
  elementId: 'checkPayment',
  name: 'Check payment',
  domain: 'payment',
  domainLabel: 'Payments',
  businessId: 'PAY-1017',
  state: 'OPEN',
  assignee: 'bob',
  candidateGroups: ['finance'],
  candidateUsers: [],
  priority: 50,
  createdAt: '2026-12-21T09:00:00Z',
  updatedAt: '2026-12-21T09:00:00Z',
  actions: ['UNCLAIM', 'UPDATE', 'COMPLETE'],
};

const EDITABLE: JsonFormsView = {
  type: 'json-forms',
  formRef: 'check-payment@1',
  readOnly: false,
  draftable: false,
  data: {},
  schema: { type: 'object', properties: { paymentReceived: { type: 'boolean', title: 'Payment received' } } },
  uiSchema: { type: 'VerticalLayout', elements: [{ type: 'Control', scope: '#/properties/paymentReceived' }] },
};

const DECIDED_ALREADY = { status: 409, code: 'CONFLICT', detail: 'Payment PAY-1017 was decided already.' };

afterEach(() => {
  cleanup();
  completionSettled(TASK.userTaskKey);
  vi.unstubAllGlobals();
});

/** Bob completes the open task with "No". The application answers with `status`, and shows the form as `after` from then on. */
async function complete({ status, body, after }: { status: number; body?: unknown; after: JsonFormsView }) {
  let form = EDITABLE;
  const respond = (code: number, content?: unknown) => Promise.resolve(new Response(content === undefined ? null : JSON.stringify(content), { status: code }));
  vi.stubGlobal('fetch', (path: string) => {
    if (path.endsWith('/form')) return respond(200, form);
    if (!path.endsWith('/completion')) return respond(200, TASK);
    form = after;
    return respond(status, body);
  });
  chooseUser('bob');
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ToastProvider>
        <TaskWork task={TASK} />
      </ToastProvider>
    </QueryClientProvider>,
  );
  await screen.findByRole('radio', { name: 'No' });
  // JSON Forms puts its `data` prop back whenever one of its props changes, also when its first change report
  // re-renders the form 10 ms after it appeared: a click in between is undone.
  await waitFor(() => {
    fireEvent.click(answer('No'));
    expect(answer('No').checked).toBe(true);
  });
  // JSON Forms reports the change 10 ms later; act lets the form take it before "Complete task" is clicked.
  await act(() => new Promise((resolve) => setTimeout(resolve, 20)));
  fireEvent.click(screen.getByRole('button', { name: 'Complete task' }));
}

const answer = (name: string) => screen.getByRole<HTMLInputElement>('radio', { name });

// The task stays open in all of these: the application is ahead of its process.
describe('the form of an open task', () => {
  test('shows what the application has stored, read-only, once it takes no more changes', async () => {
    await complete({ status: 409, body: DECIDED_ALREADY, after: { ...EDITABLE, readOnly: true, data: { paymentReceived: true } } });

    expect(await screen.findByText('Read-only: the task is about to close')).toBeDefined();
    await waitFor(() => {
      expect(answer('Yes').checked).toBe(true);
    });
    expect(answer('Yes').disabled).toBe(true);
    expect(screen.queryByRole('button', { name: 'Complete task' })).toBeNull();
    expect(screen.getByRole('alert').textContent).toContain('Payment PAY-1017 was decided already.');
  });

  test('keeps what the user entered while the application still takes changes', async () => {
    await complete({ status: 409, body: DECIDED_ALREADY, after: { ...EDITABLE, data: { paymentReceived: true } } });

    expect(await screen.findByText("Couldn't complete the task")).toBeDefined();
    expect(answer('No').checked).toBe(true);
    expect(answer('No').disabled).toBe(false);
  });

  test('is locked after a 202, because the completion still waits for Camunda', async () => {
    await complete({ status: 202, after: EDITABLE });

    expect(await screen.findByText('Check payment submitted. The task closes once Camunda has completed it.')).toBeDefined();
    expect(screen.getByText('Waiting for Camunda to complete the task')).toBeDefined();
    expect(answer('No').disabled).toBe(true);
    expect(screen.getByRole<HTMLButtonElement>('button', { name: 'Complete task' }).disabled).toBe(true);
  });
});
