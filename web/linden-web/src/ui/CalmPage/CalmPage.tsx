import type { ReactNode } from 'react';
import { AppLockup } from '../AppLockup/AppLockup';
import { FrontLayout } from '../FrontLayout/FrontLayout';
import styles from './CalmPage.module.css';

interface CalmPageProps {
  /** A heading and a line – or only a line (*Logging in…*). */
  readonly children: ReactNode;
  /** The one way on – low, where the front door's Log in sits. */
  readonly action?: ReactNode;
}

/**
 * A quiet screen before logging in (UX-011): the front door's frame and light, the lockup at about the same height,
 * a few words in the middle, one way on – no people, no grey box, no footer.
 */
export function CalmPage({ children, action }: CalmPageProps) {
  return (
    <FrontLayout
      welcome={
        <div className={styles.message}>
          <AppLockup />
          {children}
        </div>
      }
      action={action}
    />
  );
}
