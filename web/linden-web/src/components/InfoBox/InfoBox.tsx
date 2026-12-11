import type { ReactNode } from 'react';
import styles from './InfoBox.module.css';

interface InfoBoxProps {
  /** `lock` only where the sentence is a privacy promise that is true; otherwise `info`. */
  readonly icon: 'lock' | 'info';
  readonly children: ReactNode;
}

/** The grey info box (design system v1) – a short explanation or a promise, at most one per screen; never an error. */
export function InfoBox({ icon, children }: InfoBoxProps) {
  return (
    <div className={styles.box}>
      <svg className={styles.icon} width="20" height="20" viewBox="0 0 24 24" aria-hidden="true">
        {icon === 'lock' ? (
          <>
            <rect x="5" y="10.5" width="14" height="10" rx="2.5" />
            <path d="M8 10.5V8a4 4 0 0 1 8 0v2.5" />
          </>
        ) : (
          <>
            <circle cx="12" cy="12" r="9" />
            <path d="M12 11v5" />
            <path d="M12 8h.01" />
          </>
        )}
      </svg>
      <p className={styles.text}>{children}</p>
    </div>
  );
}
