import type { ReactNode } from 'react';
import styles from './AppLayout.module.css';

interface AppLayoutProps {
  /** The screen itself – it grows, so the bottom bar always sits at the bottom. */
  readonly children: ReactNode;
  /** The bar at the bottom, the same on every main screen; left out on screens where you type (New kreds). */
  readonly bottomBar?: ReactNode;
}

/**
 * The frame of every screen after logging in: the whole height below the test banner, the screen in it, the bottom
 * bar at the bottom – only the screen scrolls, inside the frame. Each screen brings its own header.
 */
export function AppLayout({ children, bottomBar }: AppLayoutProps) {
  return (
    <div className={styles.frame}>
      <main className={styles.screen}>{children}</main>
      {bottomBar !== undefined && <div className={styles.bottomBar}>{bottomBar}</div>}
    </div>
  );
}
