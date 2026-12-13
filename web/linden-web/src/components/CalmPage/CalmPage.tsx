import type { ReactNode } from 'react';
import { AppSymbol } from '../AppSymbol/AppSymbol';
import styles from './CalmPage.module.css';

interface CalmPageProps {
  readonly children: ReactNode;
  /** The one way on – at thumb height. */
  readonly action?: ReactNode;
}

/** A quiet screen in the front door's look: the symbol placed high, a few words, one way on (UX-011). */
export function CalmPage({ children, action }: CalmPageProps) {
  return (
    <main className={styles.page}>
      <div className={styles.top}>
        <AppSymbol decorative />
        {children}
      </div>
      {action !== undefined && <div className={styles.bottom}>{action}</div>}
    </main>
  );
}

export const calmDots = styles.dots;
