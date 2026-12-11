import styles from './AppSymbol.module.css';

interface AppSymbolProps {
  /** Width and height in pixels – 128 on the front door (UX-011). */
  readonly size?: number;
  /**
   * `true` where a heading next to it already says where you are – then screen readers skip it. Read at most once per
   * screen, as *"App symbol: a tree in a circle"* (UX-011).
   */
  readonly decorative?: boolean;
}

/**
 * The placeholder app symbol – a linden tree with a round crown in a closed ring (`DESIGN.md` § 9, design system v1).
 * One drawing for light and dark: the colours are the `symbol-*` tokens. Placeholder only – the final logo comes with
 * the product name. Never redraw it with straight branches.
 */
export function AppSymbol({ size = 128, decorative = false }: AppSymbolProps) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="70 50 120 120"
      {...(decorative ? { 'aria-hidden': true } : { role: 'img', 'aria-label': 'App symbol: a tree in a circle' })}
    >
      <circle className={styles.ring} cx="130" cy="110" r="54" />
      <path className={styles.trunk} d="M124 152 Q127 132 126 112 L134 112 Q133 132 137 152 Z" />
      <path className={styles.branch} d="M130 122 Q122 112 114 104" />
      <path className={styles.branch} d="M131 120 Q139 110 145 100" />
      <circle className={styles.crown} cx="106" cy="102" r="15" />
      <circle className={styles.crown} cx="154" cy="100" r="15" />
      <circle className={styles.crown} cx="118" cy="84" r="17" />
      <circle className={styles.crown} cx="143" cy="83" r="17" />
      <circle className={styles.crown} cx="130" cy="96" r="19" />
      <circle className={styles.crownLight} cx="122" cy="76" r="13" />
      <circle className={styles.crownLight} cx="139" cy="78" r="11" />
      <circle className={styles.crownLight} cx="112" cy="94" r="10" />
      <path className={styles.ground} d="M104 153 Q130 147 156 153" />
    </svg>
  );
}
