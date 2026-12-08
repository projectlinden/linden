import { createBrowserRouter } from 'react-router';
import { RouteError } from './RouteError';
import { App } from '../App';
import { FrontDoor } from './FrontDoor';
import { RequireLogin } from './RequireLogin';
import { CALLBACK_PATH } from '../auth/user-manager';
import { LoginCallback } from './LoginCallback';

/**
 * Every screen and its address (React Router, data mode – decided by the user 2026-12-08).
 * Everything inside RequireLogin needs a login; the API checks the token anyway – the guard is for the person, the
 * API is the protection.
 */
export const router = createBrowserRouter([
  {
    ErrorBoundary: RouteError, // every crash and every unknown address ends here
    children: [
      { path: '/', Component: FrontDoor },
      { path: CALLBACK_PATH, Component: LoginCallback },
      {
        Component: RequireLogin,
        children: [{ path: '/stuen', Component: App }], // App is the placeholder until Stuen is built
      },
    ],
  },
]);
