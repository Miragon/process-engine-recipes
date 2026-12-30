/** The cookie the backend sets on every response (Spring Security, SPA mode). */
export const CSRF_COOKIE = 'XSRF-TOKEN';

/** The header the backend expects the token in on every changing request. */
export const CSRF_HEADER = 'X-XSRF-TOKEN';

const CHANGING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

/** The CSRF token from a cookie string as document.cookie holds it; undefined when the cookie is missing. */
export function csrfToken(cookies: string): string | undefined {
  for (const cookie of cookies.split(';')) {
    const [name, ...value] = cookie.trim().split('=');
    if (name === CSRF_COOKIE) {
      try {
        return decodeURIComponent(value.join('='));
      } catch {
        return undefined;
      }
    }
  }
  return undefined;
}

export function needsCsrfToken(method: string): boolean {
  return CHANGING_METHODS.has(method.toUpperCase());
}
