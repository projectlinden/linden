import { Navigate, Outlet } from 'react-router';
import { useAuth } from '../auth/auth-context';

/** A layout route: shows its child screen only when logged in; otherwise back to the front door. */
export function RequireLogin() {
  const { state } = useAuth();
  if (state.status === 'starting') {
    return null; // a few milliseconds while the login is read – no flash of the front door
  }
  if (state.status === 'logged-out') {
    return <Navigate to="/" replace />;
  }
  return <Outlet />;
}
