import { lazy, Suspense } from 'react';

/**
 * TanStack Query's devtools – the cached API answers, on screen. Only on the development server (`npm run dev`):
 * `import.meta.env.DEV` is false in every build, so Vite leaves the import out and the devtools never ship.
 * `VITE_QUERY_DEVTOOLS=off` in `.env.development.local` hides them while developing (restart `npm run dev`).
 */
const showDevtools = import.meta.env.DEV && import.meta.env.VITE_QUERY_DEVTOOLS !== 'off';

const DevtoolsPanel = showDevtools
  ? lazy(() => import('@tanstack/react-query-devtools').then((module) => ({ default: module.ReactQueryDevtools })))
  : null;

export function QueryDevtools() {
  if (DevtoolsPanel === null) {
    return null;
  }
  return (
    <Suspense fallback={null}>
      <DevtoolsPanel initialIsOpen={false} />
    </Suspense>
  );
}
