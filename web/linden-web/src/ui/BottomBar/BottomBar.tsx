import type { ReactNode } from 'react';
import { NavLink } from 'react-router';
import { Icon, type IconName } from '../Icon/Icon';
import { SoonLabel } from '../SoonLabel/SoonLabel';
import styles from './BottomBar.module.css';

/** The bar at the bottom of every screen after logging in (design system v1): four places, each an icon with its word. */
export function BottomBar({ children }: { readonly children: ReactNode }) {
  return (
    <nav className={styles.bar} aria-label="Main">
      {children}
    </nav>
  );
}

interface BottomBarLinkProps {
  readonly to: string;
  readonly icon: IconName;
  readonly label: string;
  /** The one action in the bar (glimt +): a filled circle in the action colour. */
  readonly emphasis?: boolean;
}

/** A place that exists. The one you are on is in the action colour and tells screen readers so (aria-current). */
export function BottomBarLink({ to, icon, label, emphasis = false }: BottomBarLinkProps) {
  return (
    <NavLink
      to={to}
      className={({ isActive }) =>
        [styles.item, emphasis && styles.emphasis, isActive && !emphasis && styles.current].filter(Boolean).join(' ')
      }
    >
      {emphasis ? (
        <span className={styles.circle}>
          <Icon name={icon} size={18} />
        </span>
      ) : (
        <Icon name={icon} />
      )}
      <span>{label}</span>
    </NavLink>
  );
}

interface BottomBarSoonProps {
  readonly icon: IconName;
  readonly label: string;
  /** Tapping it says what is coming. */
  readonly onClick: () => void;
}

/** A place that isn't built yet: readable, never crossed out, marked soon (DESIGN.md § 4). */
export function BottomBarSoon({ icon, label, onClick }: BottomBarSoonProps) {
  return (
    <button type="button" className={styles.item} onClick={onClick} aria-label={`${label} – coming soon`}>
      <span className={styles.iconWithSoon}>
        <Icon name={icon} />
        <span className={styles.soon}>
          <SoonLabel />
        </span>
      </span>
      <span>{label}</span>
    </button>
  );
}
