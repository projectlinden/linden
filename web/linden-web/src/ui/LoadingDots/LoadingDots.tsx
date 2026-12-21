import styles from './LoadingDots.module.css';

/** Three softly pulsing dots – "still working". Decoration only: the words next to them say what is happening. */
export function LoadingDots() {
  return (
    <span className={styles.dots} aria-hidden="true">
      <span />
      <span />
      <span />
    </span>
  );
}
