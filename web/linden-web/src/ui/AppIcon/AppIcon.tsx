import { useId } from 'react';
import styles from './AppIcon.module.css';

interface MarkProps {
  /** The small version – a thicker ring and bigger dots, so it still reads in a browser tab. */
  readonly small: boolean;
}

/**
 * The icon's shapes in a 100 × 100 box: the orange tile with its lighter horizon band below, the cream ring and the two
 * dots for two people – and, in dark mode only, a faint lighter edge. Shared by {@link AppIcon} and `AppLockup`, so the
 * icon is drawn in one place. The clip path's id is unique per icon on the page.
 */
export function LogoMark({ small }: MarkProps) {
  const tile = useId();
  return (
    <>
      <defs>
        <clipPath id={tile}>
          <rect width="100" height="100" rx="23" />
        </clipPath>
      </defs>
      <rect className={styles.tile} width="100" height="100" rx="23" />
      <g clipPath={`url(#${tile})`}>
        <rect className={styles.horizon} y="64" width="100" height="100" />
        <circle className={styles.ring} cx="50" cy="56" r="18" strokeWidth={small ? 12 : 10} />
        <circle className={styles.dotOne} cx="39" cy="25" r={small ? 8 : 6.5} />
        <circle className={styles.dotTwo} cx="61" cy="25" r={small ? 8 : 6.5} />
      </g>
      <rect className={styles.edge} x="1" y="1" width="98" height="98" rx="22" />
    </>
  );
}

interface AppIconProps {
  /** Width and height in pixels. */
  readonly size?: number;
  /**
   * `true` where the name stands next to it (the wordmark, a heading) – then screen readers skip it. Otherwise it is
   * read as *"Klön"*.
   */
  readonly decorative?: boolean;
}

/**
 * The app icon (UX-017, changed 2027-01-01): the ö on a horizon – an orange tile with a lighter band below (like the
 * avatars' horizon), a cream ring and two dots for two people. The same in light and dark; the colours are the
 * `brand-*` tokens. Below 48 px the small version is drawn. Never recoloured, stretched or outlined.
 */
export function AppIcon({ size = 96, decorative = false }: AppIconProps) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 100 100"
      {...(decorative ? { 'aria-hidden': true } : { role: 'img', 'aria-label': 'Klön' })}
    >
      <LogoMark small={size < 48} />
    </svg>
  );
}
