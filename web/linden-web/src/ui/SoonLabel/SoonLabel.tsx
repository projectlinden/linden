import styles from './SoonLabel.module.css';

/**
 * The quiet "soon" tag on something that isn't built yet (design system v1). Decorative: the control it sits on says
 * "coming soon" in its own label, so screen readers don't hear it twice.
 */
export function SoonLabel() {
  return (
    <span className={styles.label} aria-hidden="true">
      soon
    </span>
  );
}
