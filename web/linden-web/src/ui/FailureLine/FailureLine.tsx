import styles from './FailureLine.module.css';

interface FailureLineProps {
  /** Our own calm sentence – never text from the network (UX-002); `null` shows nothing. */
  readonly text: string | null;
  /** The *Reference* under an error on our side, so a bug can be found in the logs. */
  readonly reference?: string;
}

/** The line under the button that was tapped when something went wrong (UX-002). Always there, so screen readers hear it. */
export function FailureLine({ text, reference }: FailureLineProps) {
  return (
    <div className={styles.line} aria-live="polite">
      {text !== null && (
        <>
          <p className={styles.text}>{text}</p>
          {reference !== undefined && <p className={styles.reference}>Reference: {reference}</p>}
        </>
      )}
    </div>
  );
}
