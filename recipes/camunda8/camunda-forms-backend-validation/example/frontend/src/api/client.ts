import createClient, { type Middleware } from 'openapi-fetch';
import type { components, paths } from '../generated/api.ts';
import { CSRF_HEADER, csrfToken, needsCsrfToken } from './csrf.ts';

export type CurrentUser = components['schemas']['CurrentUser'];
export type Role = CurrentUser['roles'][number];
export type TaskSummary = components['schemas']['TaskSummary'];
export type Form = components['schemas']['Form'];
export type FormValues = Form['data'];
export type Application = components['schemas']['Application'];
export type Problem = components['schemas']['Problem'];
export type Violation = components['schemas']['Violation'];

/** Sends the CSRF token of the cookie as header on every changing request. */
const csrf: Middleware = {
  onRequest({ request }) {
    const token = csrfToken(document.cookie);
    if (token !== undefined && needsCsrfToken(request.method)) {
      request.headers.set(CSRF_HEADER, token);
    }
    return request;
  }
};

/**
 * The only way the UI talks to the API: paths, parameters, bodies and responses come from the backend's OpenAPI spec
 * (npm run generate:api), so a changed API breaks the type check, not the user.
 */
export const api = createClient<paths>({ baseUrl: window.location.origin, credentials: 'same-origin' });
api.use(csrf);

/**
 * Signs in through the form login of Spring Security, which is no controller and so not in the spec. The first GET
 * hands out the CSRF cookie; the GET after the login hands out a new one, because Spring Security replaces the token
 * on login.
 */
export async function signIn(username: string, password: string): Promise<CurrentUser | undefined> {
  await api.GET('/api/me');
  const response = await fetch(`${window.location.origin}/api/login`, {
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded', [CSRF_HEADER]: csrfToken(document.cookie) ?? '' },
    body: new URLSearchParams({ username, password })
  });
  if (!response.ok) {
    return undefined;
  }
  const { data } = await api.GET('/api/me');
  return data;
}

export async function signOut(): Promise<void> {
  await fetch(`${window.location.origin}/api/logout`, {
    method: 'POST',
    credentials: 'same-origin',
    headers: { [CSRF_HEADER]: csrfToken(document.cookie) ?? '' }
  });
}
