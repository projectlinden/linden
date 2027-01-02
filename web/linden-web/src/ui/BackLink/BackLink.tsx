import { Link } from 'react-router';
import styles from './BackLink.module.css';

interface BackLinkProps {
  readonly to: string;
  /** Where it leads – *Stuen*. Shown as *‹ Stuen*. */
  readonly label: string;
}

/** The way back on a screen you moved to (DESIGN.md § 0 point 5): *‹ Stuen*, top left, in the action text colour. */
export function BackLink({ to, label }: BackLinkProps) {
  return (
    <Link to={to} className={styles.link}>
      <span aria-hidden="true">‹ </span>
      {label}
    </Link>
  );
}
