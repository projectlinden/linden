import type { ReactNode } from 'react';
import { Link } from 'react-router';
import styles from './YouLink.module.css';

interface YouLinkProps {
  /** Where "You" lives. */
  readonly to: string;
  /** The person's Avatar once they have a name; until then a quiet outline of a person. */
  readonly avatar?: ReactNode;
}

/** The way to "You" in a screen's header (design system v1): a round link, the person's avatar in it. */
export function YouLink({ to, avatar }: YouLinkProps) {
  return (
    <Link to={to} className={styles.link} aria-label="You – your kredse and log out">
      {avatar ?? (
        <svg width="22" height="22" viewBox="0 0 24 24" aria-hidden="true" className={styles.person}>
          <circle cx="12" cy="8.5" r="3.5" />
          <path d="M5 19.5a7 7 0 0 1 14 0" />
        </svg>
      )}
    </Link>
  );
}
