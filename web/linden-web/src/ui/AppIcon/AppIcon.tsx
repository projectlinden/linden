import { useId } from 'react';
import styles from './AppIcon.module.css';

interface DoorProps {
  /** The small version – a wider door leaf and a bigger knob, so it still reads in a browser tab. */
  readonly small: boolean;
}

/**
 * The icon's shapes in a 100 × 100 box: the night-blue tile, the warm light in the open doorway and on the ground, the
 * cream door leaf with its knob, and – in dark mode only – a faint lighter edge. Shared by {@link AppIcon} and
 * `AppLockup`, so the icon is drawn in one place. The clip path's id is unique per icon on the page.
 */
export function DoorMark({ small }: DoorProps) {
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
        <path className={styles.ground} d="M32 80 L70 80 L94 100 H18 Z" />
        <path className={styles.light} d="M32 80 V38 Q32 20 51 20 Q70 20 70 38 V80 Z" />
        <path
          className={styles.leaf}
          d={small ? 'M32 80 V38 Q32 22 44 21 L57 26 V86 Z' : 'M32 80 V38 Q32 22 44 21 L55 26 V86 Z'}
        />
        <circle className={styles.knob} cx="49" cy="56" r={small ? 4.2 : 2.8} />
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
 * The app icon (UX-017, changed 2027-01-01): an open door with warm light on a night-blue tile – *come in, it's warm,
 * only the people you invite*. The same in light and dark; the colours are the `brand-*` tokens. Below 48 px the small
 * version is drawn. Never recoloured, stretched or outlined.
 */
export function AppIcon({ size = 96, decorative = false }: AppIconProps) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 100 100"
      {...(decorative ? { 'aria-hidden': true } : { role: 'img', 'aria-label': 'Klön' })}
    >
      <DoorMark small={size < 48} />
    </svg>
  );
}
