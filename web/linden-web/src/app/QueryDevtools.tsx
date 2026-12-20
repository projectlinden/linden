import { lazy, Suspense } from 'react';

/**
 * TanStack Query's devtools – the cached API answers, on screen. Only on the development server (`npm run dev`):
 * `import.meta.env.DEV` is false in every build, so Vite leaves the import out and the devtools never ship.
 */
const DevtoolsPanel = import.meta.env.DEV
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
