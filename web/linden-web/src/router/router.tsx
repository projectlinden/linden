import { createBrowserRouter, createRoutesFromElements, Route } from 'react-router';
import { CALLBACK_PATH } from '../auth/session/user-manager';
import { FrontDoor } from '../pages/FrontDoor/FrontDoor';
import { Home } from '../pages/Home/Home';
import { NewCircle } from '../pages/NewCircle/NewCircle';
import { NewGlimt } from '../pages/NewGlimt/NewGlimt';
import { You } from '../pages/You/You';
import { LoginCallback } from '../pages/LoginCallback/LoginCallback';
import { RequireLogin } from './RequireLogin';
import { RouteError } from '../pages/RouteError/RouteError';
import { MyNameInCircle } from '../pages/MyNameInCircle/MyNameInCircle';
import { AppLayoutRoute } from './AppLayoutRoute';

/**
 * Every screen and its address – read it like a table of contents.
 * React Router in data mode (decided 2026-12-08), written as JSX so the nesting is visible at a glance.
 * Everything inside RequireLogin needs a login; the API checks the token anyway – the guard is for the person, the
 * API is the protection. An unknown address also ends in RouteError (*There's nothing here*).
 */
export const router = createBrowserRouter(
  createRoutesFromElements(
    <Route ErrorBoundary={RouteError}>
      <Route path="/" element={<FrontDoor />} />
      <Route path={CALLBACK_PATH} element={<LoginCallback />} />
      <Route element={<RequireLogin />}>
        <Route element={<AppLayoutRoute />}>
          <Route path="/stuen" element={<Home />} />
        </Route>
        <Route path="/you" element={<You />} />
        <Route path="/circles/new" element={<NewCircle />} />
        <Route path="/glimt/new" element={<NewGlimt />} />
        <Route path="/circles/:circleId/my-name" element={<MyNameInCircle />} />
      </Route>
    </Route>,
  ),
);
