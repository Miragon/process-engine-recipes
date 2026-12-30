import { render, screen } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type { TaskSummary } from '../src/api/client.ts';
import { TaskListPage } from '../src/pages/TaskListPage.tsx';
import { server } from './server.ts';

const task = (key: string): TaskSummary => ({
  key,
  name: 'Check credit rating',
  processInstanceKey: `pi-${key}`,
  createdAt: '2026-12-01T09:00:00Z'
});

describe('the task list', () => {
  it('leaves out tasks this session completed, which the search still lists for a moment', async () => {
    server.use(http.get('*/api/tasks', () => HttpResponse.json([task('1'), task('2')])));

    render(<TaskListPage completed={new Set(['1'])} onOpen={() => undefined} />);

    expect(await screen.findByText('pi-2')).toBeDefined();
    expect(screen.queryByText('pi-1')).toBeNull();
  });

  it('says so when the roles have no task', async () => {
    server.use(http.get('*/api/tasks', () => HttpResponse.json([])));

    render(<TaskListPage completed={new Set()} onOpen={() => undefined} />);

    expect(await screen.findByText('No open tasks for your roles.')).toBeDefined();
  });
});
