import type { ReactNode } from 'react';
import styles from './InfoBox.module.css';

interface InfoBoxProps {
  /**
   * `lock` only where the sentence is a privacy promise that is true; `people` where it says who will see something;
   * otherwise `info`.
   */
  readonly icon?: 'lock' | 'people' | 'info';
  /** In place of the icon – e.g. the faces of who will see a glimt (DESIGN.md, New glimt). */
  readonly leading?: ReactNode;
  readonly children: ReactNode;
}

/** The grey info box (design system v1) – a short explanation or a promise, at most one per screen; never an error. */
export function InfoBox({ icon = 'info', leading, children }: InfoBoxProps) {
  return (
    <div className={leading === undefined ? styles.box : [styles.box, styles.withLeading].join(' ')}>
      {leading ?? (
        <svg className={styles.icon} width="20" height="20" viewBox="0 0 24 24" aria-hidden="true">
          {icon === 'lock' && (
            <>
              <rect x="5" y="10.5" width="14" height="10" rx="2.5" />
              <path d="M8 10.5V8a4 4 0 0 1 8 0v2.5" />
            </>
          )}
          {icon === 'people' && (
            <>
              <circle cx="9" cy="8" r="3.5" />
              <path d="M3 19.5c0-3.3 2.7-5.5 6-5.5s6 2.2 6 5.5" />
              <path d="M16 4.6a3.5 3.5 0 0 1 0 6.8" />
              <path d="M18 14.3c1.8.7 3 2.6 3 5.2" />
            </>
          )}
          {icon === 'info' && (
            <>
              <circle cx="12" cy="12" r="9" />
              <path d="M12 11v5" />
              <path d="M12 8h.01" />
            </>
          )}
        </svg>
      )}
      <p className={styles.text}>{children}</p>
    </div>
  );
}
