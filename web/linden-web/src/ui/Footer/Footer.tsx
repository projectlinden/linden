import styles from './Footer.module.css';

/**
 * The quiet line at the bottom (design system v1 → Footer, variant "app"): MADE IN THE NORDICS – on the front door
 * only; after logging in the bottom bar lives there. Where it sits is the page's business, not the footer's.
 */
export function Footer() {
  return (
    <footer className={styles.footer}>
      <p className={styles.line}>MADE IN THE NORDICS</p>
    </footer>
  );
}
