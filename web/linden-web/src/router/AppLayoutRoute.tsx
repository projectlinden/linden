import { Outlet } from 'react-router';
import { AppLayout } from '../ui/AppLayout/AppLayout';
import { BottomBar, BottomBarLink, BottomBarSoon } from '../ui/BottomBar/BottomBar';

/** Every screen after logging in, inside the app's frame. The screen appears where the Outlet is. */
export function AppLayoutRoute() {
  return (
    <AppLayout
      bottomBar={
        <BottomBar>
          <BottomBarLink to="/stuen" icon="home" label="Stuen" />
          {/* The "soon" sheets that explain find and nyt come in a later step. */}
          <BottomBarSoon icon="search" label="find" onClick={() => undefined} />
          <BottomBarLink to="/glimt/new" icon="plus" label="glimt" emphasis />
          <BottomBarSoon icon="bell" label="nyt" onClick={() => undefined} />
        </BottomBar>
      }
    >
      <Outlet />
    </AppLayout>
  );
}
