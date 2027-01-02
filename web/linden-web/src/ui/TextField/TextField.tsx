import { useId } from 'react';
import styles from './TextField.module.css';

/** The counter shows only near the end – a quiet hint, not a score. */
const COUNTER_SHOWS_FROM_LEFT = 10;

const count = new Intl.NumberFormat('en-GB');

interface TextFieldProps {
  readonly label: string;
  /** A quiet note after the label – e.g. what a Nordic word means (*Danish for a glimpse*, VISION § 3). */
  readonly labelNote?: string;
  readonly value: string;
  readonly onChange: (value: string) => void;
  readonly placeholder?: string;
  /** Characters as a person sees them – the page counts them (an emoji is one) and passes both numbers. */
  readonly length?: { readonly used: number; readonly max: number; readonly showFromLeft?: number };
  /** A calm sentence under the field; `null` when all is well. */
  readonly error?: string | null;
  /** A quiet line under the field that isn't an error – e.g. that a long paste was shortened. Hidden by an error. */
  readonly note?: string | null;
  readonly autoFocus?: boolean;
  /** `question` – the label is the page's big question (*What should we call it?*), not a small field name. */
  readonly labelStyle?: 'label' | 'question';
  /** A longer text with line breaks – a glimt: the field starts a few lines high and grows with the text. */
  readonly multiline?: boolean;
}

/**
 * A text with its label above, a quiet counter near the end, and a calm error line under it – one line, or with
 * `multiline` a field that grows with what is written.
 */
export function TextField({
  label,
  labelNote,
  value,
  onChange,
  placeholder,
  length,
  error = null,
  note = null,
  autoFocus,
  labelStyle = 'label',
  multiline = false,
}: TextFieldProps) {
  const inputId = useId();
  const errorId = useId();
  const showCounter =
    length !== undefined && length.max - length.used <= (length.showFromLeft ?? COUNTER_SHOWS_FROM_LEFT);

  return (
    <div className={styles.field}>
      <label className={labelStyle === 'question' ? styles.question : styles.label} htmlFor={inputId}>
        {label}
        {labelNote !== undefined && <span className={styles.labelNote}> · {labelNote}</span>}
      </label>
      {multiline ? (
        <textarea
          id={inputId}
          className={[styles.input, styles.multiline].join(' ')}
          value={value}
          placeholder={placeholder}
          autoFocus={autoFocus}
          rows={5}
          aria-invalid={error !== null}
          aria-describedby={error === null && note === null ? undefined : errorId}
          onChange={(event) => {
            onChange(event.target.value);
          }}
        />
      ) : (
        <input
          id={inputId}
          className={styles.input}
          type="text"
          value={value}
          placeholder={placeholder}
          autoFocus={autoFocus}
          aria-invalid={error !== null}
          aria-describedby={error === null && note === null ? undefined : errorId}
          onChange={(event) => {
            onChange(event.target.value);
          }}
        />
      )}
      <div className={styles.below}>
        <p id={errorId} className={error === null ? styles.note : styles.error} aria-live="polite">
          {error ?? note}
        </p>
        {showCounter && (
          <p className={styles.counter}>
            {count.format(length.used)} / {count.format(length.max)}
          </p>
        )}
      </div>
    </div>
  );
}
