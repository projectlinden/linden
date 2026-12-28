import { useId } from 'react';
import styles from './TextField.module.css';

/** The counter shows only near the end – a quiet hint, not a score. */
const COUNTER_SHOWS_FROM_LEFT = 10;

interface TextFieldProps {
  readonly label: string;
  readonly value: string;
  readonly onChange: (value: string) => void;
  readonly placeholder?: string;
  /** Characters as a person sees them – the page counts them (an emoji is one) and passes both numbers. */
  readonly length?: { readonly used: number; readonly max: number };
  /** A calm sentence under the field; `null` when all is well. */
  readonly error?: string | null;
  readonly autoFocus?: boolean;
  /** `question` – the label is the page's big question (*What should we call it?*), not a small field name. */
  readonly labelStyle?: 'label' | 'question';
}

/** One line of text with its label above, a quiet counter near the end, and a calm error line under it. */
export function TextField({
  label,
  value,
  onChange,
  placeholder,
  length,
  error = null,
  autoFocus,
  labelStyle = 'label',
}: TextFieldProps) {
  const inputId = useId();
  const errorId = useId();
  const showCounter = length !== undefined && length.max - length.used <= COUNTER_SHOWS_FROM_LEFT;

  return (
    <div className={styles.field}>
      <label className={labelStyle === 'question' ? styles.question : styles.label} htmlFor={inputId}>
        {label}
      </label>
      <input
        id={inputId}
        className={styles.input}
        type="text"
        value={value}
        placeholder={placeholder}
        autoFocus={autoFocus}
        aria-invalid={error !== null}
        aria-describedby={error === null ? undefined : errorId}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
      <div className={styles.below}>
        <p id={errorId} className={styles.error} aria-live="polite">
          {error}
        </p>
        {showCounter && (
          <p className={styles.counter}>
            {length.used} / {length.max}
          </p>
        )}
      </div>
    </div>
  );
}
