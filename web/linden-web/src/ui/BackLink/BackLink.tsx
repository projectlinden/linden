import { Link } from 'react-router';
import { Icon } from '../Icon/Icon';
import styles from './BackLink.module.css';

interface BackLinkProps {
  readonly to: string;
  /** Where it leads – *Stuen*, *You*. */
  readonly label: string;
}

/**
 * The way back on a screen you moved to (DESIGN.md § 4, decided 2027-01-02): top left, a chevron and the place's name,
 * in the action text colour, never underlined. Screen readers hear *"Back to Stuen"*.
 */
export function BackLink({ to, label }: BackLinkProps) {
  return (
    <Link to={to} className={styles.link} aria-label={`Back to ${label}`}>
      <Icon name="chevron-left" size={20} />
      {label}
    </Link>
  );
}
