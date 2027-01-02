import styles from './Icon.module.css';

/** Every icon the app draws, by name – one place, one stroke style. */
export type IconName = 'home' | 'search' | 'plus' | 'bell' | 'candle' | 'person' | 'chevron-left';

const PATHS: Record<IconName, string[]> = {
  home: ['M4 11.5 12 5l8 6.5', 'M6.5 10v9h11v-9', 'M10.5 19v-4.5h3V19'],
  search: ['M11 4.5a6.5 6.5 0 1 1 0 13 6.5 6.5 0 0 1 0-13Z', 'm16 16 4 4'],
  plus: ['M12 5v14', 'M5 12h14'],
  'chevron-left': ['M14.5 6 8.5 12l6 6'],
  bell: ['M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15z', 'M10 20.5a2 2 0 0 0 4 0'],
  candle: ['M10 10h4a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-4a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2Z', 'M12 10V7.5'],
  person: ['M12 5a3.5 3.5 0 1 1 0 7 3.5 3.5 0 0 1 0-7Z', 'M5 19.5a7 7 0 0 1 14 0'],
};

interface IconProps {
  readonly name: IconName;
  /** Width and height in pixels. */
  readonly size?: number;
}

/**
 * A line icon in the text colour around it (`currentColor`), so light, dark and an active tab colour it for free.
 * Always decorative: the button or link it sits in carries the words.
 */
export function Icon({ name, size = 24 }: IconProps) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" aria-hidden="true" className={styles.icon}>
      {PATHS[name].map((path) => (
        <path key={path} d={path} />
      ))}
    </svg>
  );
}
