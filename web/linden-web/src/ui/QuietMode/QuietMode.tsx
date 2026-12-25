import { SoonLabel } from '../SoonLabel/SoonLabel';
import styles from './QuietMode.module.css';

interface HyggePillProps {
  /** Tapping it says what hygge will be – it isn't built yet. */
  readonly onClick: () => void;
}

/** The hygge pill in Stuen's header (design system v1): a candle and "hygge", marked soon until it exists. */
export function QuietMode({ onClick }: HyggePillProps) {
  return (
    <button type="button" className={styles.pill} onClick={onClick} aria-label="hygge – coming soon">
      <svg width="22" height="22" viewBox="0 0 24 24" aria-hidden="true" className={styles.candle}>
        <rect x="8" y="10" width="8" height="11" rx="2" />
        <path d="M12 10V7.5" />
      </svg>
      <span>hygge</span>
      <span className={styles.soon}>
        <SoonLabel />
      </span>
    </button>
  );
}
