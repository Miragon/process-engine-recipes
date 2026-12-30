import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { api } from '../src/api/client.ts';
import { CSRF_HEADER, csrfToken, needsCsrfToken } from '../src/api/csrf.ts';
import { server } from './server.ts';

describe('the CSRF token', () => {
  it('is read from the cookie', () => {
    expect(csrfToken('a=1; XSRF-TOKEN=abc%3D%3D; b=2')).toBe('abc==');
    expect(csrfToken('a=1')).toBeUndefined();
    expect(csrfToken('XSRF-TOKEN=%E0%A4%A')).toBeUndefined();
  });

  it('is needed by changing requests only', () => {
    expect(needsCsrfToken('post')).toBe(true);
    expect(needsCsrfToken('GET')).toBe(false);
  });

  it('travels as header with every submission', async () => {
    document.cookie = 'XSRF-TOKEN=token-1';
    let header: string | null = null;
    server.use(
      http.post('*/api/tasks/:taskKey/form', ({ request }) => {
        header = request.headers.get(CSRF_HEADER);
        return new HttpResponse(null, { status: 204 });
      })
    );

    await api.POST('/api/tasks/{taskKey}/form', { params: { path: { taskKey: '1' } }, body: {} });

    expect(header).toBe('token-1');
  });
});
