import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { SoonLabel } from '../SoonLabel/SoonLabel';
import styles from './ListCard.module.css';

interface ListCardProps {
  /** The small heading above the card – *Your kredse*. */
  readonly heading?: string;
  readonly children: ReactNode;
}

/** A white card of rows with thin lines between them (the *You* page): a list, read as one by screen readers. */
export function ListCard({ heading, children }: ListCardProps) {
  return (
    <section className={styles.section}>
      {heading !== undefined && <h2 className={styles.heading}>{heading}</h2>}
      <ul className={styles.card}>{children}</ul>
    </section>
  );
}

interface ListRowProps {
  readonly title: string;
  /** The quiet line under the title – *You started it*, *7 people in your kredse*. */
  readonly subtitle?: string;
  /** Before the words – faces. */
  readonly leading?: ReactNode;
  /** After the words – faces. */
  readonly trailing?: ReactNode;
  /** Where the row leads; then it shows a ›. Left out while the place isn't built. */
  readonly to?: string;
  /** Not built yet: the quiet *soon* label, no ›, and screen readers hear "coming soon". */
  readonly soon?: boolean;
}

/** One row of a ListCard. Tappable only when it leads somewhere – a › that goes nowhere would feel broken. */
export function ListRow({ title, subtitle, leading, trailing, to, soon = false }: ListRowProps) {
  const content = (
    <>
      {leading}
      <span className={styles.words}>
        <span className={styles.title}>
          {title}
          {soon && (
            <>
              {' '}
              <SoonLabel />
              <span className={styles.hidden}>, coming soon</span>
            </>
          )}
        </span>
        {subtitle !== undefined && <span className={styles.subtitle}>{subtitle}</span>}
      </span>
      {trailing}
      {to !== undefined && !soon && (
        <span className={styles.chevron} aria-hidden="true">
          ›
        </span>
      )}
    </>
  );
  return (
    <li className={styles.item}>
      {to !== undefined && !soon ? (
        <Link to={to} className={styles.row}>
          {content}
        </Link>
      ) : (
        <div className={styles.row}>{content}</div>
      )}
    </li>
  );
}

/** The last row of a card as an action – *+ Create a kreds*. */
export function ListActionRow({ to, children }: { readonly to: string; readonly children: ReactNode }) {
  return (
    <li className={styles.item}>
      <Link to={to} className={[styles.row, styles.action].join(' ')}>
        {children}
      </Link>
    </li>
  );
}
