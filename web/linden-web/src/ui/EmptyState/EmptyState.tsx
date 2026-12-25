import type { ReactNode } from 'react';
import styles from './EmptyState.module.css';

interface EmptyStateProps {
  readonly title: string;
  readonly text: string;
  /** The one way on – usually a ButtonLink. */
  readonly action?: ReactNode;
}

/**
 * When a screen has nothing to show yet (UX-008): a title, one line saying what will appear here, and the way to
 * start. Centred in the free height of the screen – never a blank page, never "No data".
 */
export function EmptyState({ title, text, action }: EmptyStateProps) {
  return (
    <section className={styles.empty}>
      <h2 className={styles.title}>{title}</h2>
      <p className={styles.text}>{text}</p>
      {action}
    </section>
  );
}
