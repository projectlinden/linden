import styles from './AppIcon.module.css';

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
 * The app icon (UX-017, design system v1 → assets → Logo): the simple ö – a teal tile, a cream o and two dots, two
 * people. The same in light and dark; the colours are the `brand-*` tokens. Below 48 px the small version is drawn
 * (bigger dots, a thicker o). Never recoloured, stretched or outlined.
 */
export function AppIcon({ size = 96, decorative = false }: AppIconProps) {
  const small = size < 48;
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 96 96"
      {...(decorative ? { 'aria-hidden': true } : { role: 'img', 'aria-label': 'Klön' })}
    >
      <rect className={styles.tile} width="96" height="96" rx="24" />
      <circle className={styles.dotOne} cx="36" cy="24" r={small ? 9.5 : 8.5} />
      <circle className={styles.dotTwo} cx="60" cy="24" r={small ? 9.5 : 8.5} />
      <circle className={styles.mark} cx="48" cy="59" r="20" strokeWidth={small ? 11.5 : 10} />
    </svg>
  );
}
