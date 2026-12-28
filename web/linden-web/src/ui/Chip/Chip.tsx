import styles from './Chip.module.css';

interface ChipProps {
  readonly label: string;
  readonly onSelect: () => void;
}

/** A small rounded button for a quick choice – e.g. a name idea that fills the field above it. */
export function Chip({ label, onSelect }: ChipProps) {
  return (
    <button type="button" className={styles.chip} onClick={onSelect}>
      {label}
    </button>
  );
}
