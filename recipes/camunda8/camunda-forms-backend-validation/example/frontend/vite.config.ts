import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

// The backend: one origin for the page, the session cookie and the CSRF cookie. In the stack, nginx does the same.
const BACKEND = process.env['BACKEND_URL'] ?? 'http://localhost:8081';

export default defineConfig({
  plugins: [react()],
  server: { proxy: { '/api': BACKEND } },
  // form-js with its FEEL engines is one large chunk; that is fine for a back office.
  build: { chunkSizeWarningLimit: 1000 },
  test: {
    environment: 'jsdom',
    // A host nobody serves: a request the tests do not answer reaches no server.
    environmentOptions: { jsdom: { url: 'http://frontend.test' } },
    include: ['test/**/*.test.{ts,tsx}'],
    setupFiles: ['test/setup.ts']
  }
});
