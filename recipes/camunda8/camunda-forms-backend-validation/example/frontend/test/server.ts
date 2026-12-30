import { setupServer } from 'msw/node';

/** The backend of the tests; each test adds the answers it needs with server.use(...). */
export const server = setupServer();
