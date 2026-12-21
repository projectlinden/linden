import type { ReactNode } from 'react';
import styles from './FrontLayout.module.css';

interface FrontLayoutProps {
  /** Centred in all the free height above the action. */
  readonly welcome: ReactNode;
  /** The way in, low on the screen where the thumb is. */
  readonly action?: ReactNode;
  /** The quiet line at the very bottom. Left out, its room stays – so the action sits at the same height either way. */
  readonly footer?: ReactNode;
}

/**
 * The frame of every screen before logging in (UX-011, UX-016): the warm light, one centred column, built from the
 * bottom up – the footer at the lower edge, the action just above it, the welcome centred in what is left.
 * The front door and the quiet screens share it, so their background and their button can't drift apart.
 */
export function FrontLayout({ welcome, action, footer }: FrontLayoutProps) {
  return (
    <main className={styles.page}>
      <div className={styles.frame}>
        <div className={styles.welcome}>{welcome}</div>
        {action !== undefined && <div className={styles.action}>{action}</div>}
        <div className={styles.footer}>{footer}</div>
      </div>
    </main>
  );
}
