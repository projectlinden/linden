import { useLayoutEffect, useRef, useState } from 'react';
import { Avatar, type PersonColour } from '../../../../ui/Avatar/Avatar';
import { isGlimtOpened, rememberGlimtOpened } from '../../opened-glimt';
import { timeWords } from '../../time-words';
import styles from './GlimtCard.module.css';

/** Who shared the glimt – `null` once their account is deleted: *Former member*, the neutral face. */
export interface GlimtAuthor {
  readonly name: string;
  /** Empty when the name has no letters – the avatar shows the neutral shape. */
  readonly initials: string;
  readonly colour: PersonColour;
}

interface GlimtCardProps {
  readonly postId: string;
  readonly author: GlimtAuthor | null;
  /** The kreds's name – left out when Stuen is filtered to that one kreds. */
  readonly circleName?: string;
  readonly createdAt: Date;
  /** The same moment for every card on the screen. */
  readonly now: Date;
  /**
   * The glimt's words, opened and cleaned on this phone (`readGlimt`) – shown as plain text, never as HTML. `null` when
   * this phone can't open or read it; `undefined` for the moment while it is being opened.
   */
  readonly text: string | null | undefined;
}

/**
 * One glimt in Stuen: face, *Mor · Family · 2 h*, and the words (UX-011). A long glimt shows 6 lines, then *Show more*
 * opens it in place; *Show less* folds it again and brings the glimt's top back into view if it had scrolled off
 * (UX-024 item 9). The fold is only visual – screen readers always read the whole text.
 */
export function GlimtCard({ postId, author, circleName, createdAt, now, text }: GlimtCardProps) {
  const cardRef = useRef<HTMLElement>(null);
  const textRef = useRef<HTMLParagraphElement>(null);
  const [opened, setOpened] = useState(() => isGlimtOpened(postId));
  const [cutOff, setCutOff] = useState(false);

  // Whether the 6 lines really hide something – measured again when the width or the font changes.
  useLayoutEffect(() => {
    const paragraph = textRef.current;
    if (paragraph === null || opened) {
      return;
    }
    const measure = () => {
      setCutOff(paragraph.scrollHeight > paragraph.clientHeight + 1);
    };
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(paragraph);
    return () => {
      observer.disconnect();
    };
  }, [opened, text]);

  const open = (next: boolean) => {
    setOpened(next);
    rememberGlimtOpened(postId, next);
    if (!next) {
      requestAnimationFrame(() => {
        const card = cardRef.current;
        // The screen scrolls inside its frame (AppLayout) – "scrolled off" means above the top of that, not the window.
        const screenTop = card?.closest('main')?.getBoundingClientRect().top ?? 0;
        if (card !== null && card.getBoundingClientRect().top < screenTop) {
          card.scrollIntoView({ block: 'start', behavior: prefersReducedMotion() ? 'auto' : 'smooth' });
        }
      });
    }
  };

  const name = author?.name ?? 'Former member';
  const textId = `glimt-text-${postId}`;

  return (
    <article ref={cardRef} className={styles.card}>
      <header className={styles.header}>
        <Avatar initials={author?.initials ?? ''} colour={author?.colour ?? 'granite'} />
        <p className={styles.byline}>
          <span className={styles.name}>{name}</span>
          <span className={styles.meta}>
            {circleName !== undefined && <> · {circleName}</>} ·{' '}
            <time dateTime={createdAt.toISOString()}>{timeWords(createdAt, now)}</time>
          </span>
        </p>
      </header>
      {text === null && <p className={styles.unreadable}>This glimt can&apos;t be shown on this phone.</p>}
      {text !== undefined && text !== null && text !== '' && (
        <>
          <p id={textId} ref={textRef} className={opened ? styles.text : [styles.text, styles.folded].join(' ')}>
            {text}
          </p>
          {(cutOff || opened) && (
            <button
              type="button"
              className={styles.more}
              aria-expanded={opened}
              aria-controls={textId}
              onClick={() => {
                open(!opened);
              }}
            >
              {opened ? 'Show less' : 'Show more'}
            </button>
          )}
        </>
      )}
    </article>
  );
}

function prefersReducedMotion(): boolean {
  return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}
