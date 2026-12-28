import type { ReactNode } from 'react';
import styles from './ScreenHeader.module.css';

interface ScreenHeaderProps {
  /** The screen's name – the page's one heading. */
  readonly title: string;
  /** Before the title: the Klön icon on Stuen, later a back arrow. Decorative – the title names the screen. */
  readonly leading?: ReactNode;
  /** On the right: buttons and links for this screen. */
  readonly actions?: ReactNode;
  /** `quiet` – small and centred, for pages where you type: the question below is the real heading of the page. */
  readonly variant?: 'screen' | 'quiet';
}

/** The top of a screen after logging in (design system v1): its name on the left, its actions on the right. */
export function ScreenHeader({ title, leading, actions, variant = 'screen' }: ScreenHeaderProps) {
  return (
    <header className={[styles.header, variant === 'quiet' && styles.quiet].filter(Boolean).join(' ')}>
      <h1 className={styles.title}>
        {leading}
        {title}
      </h1>
      {actions !== undefined && <div className={styles.actions}>{actions}</div>}
    </header>
  );
}
