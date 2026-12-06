import { useLayoutEffect, useRef } from 'react';
import { useLock } from '../../lock/lock-context';
import styles from './TestBanner.module.css';

/**
 * The slim red line on every screen while the fake lock is active (UX-007, web app item 5, point 4).
 *
 * It publishes its height as `--test-banner-height`, so sheets and dialogs can start below it and never cover it.
 * Goes away at the swap: with the real lock, `isReal` is true and nothing is drawn.
 */
export function TestBanner() {
  const lock = useLock();
  const banner = useRef<HTMLDivElement>(null);

  useLayoutEffect(() => {
    const element = banner.current;
    if (element === null) {
      return;
    }
    const root = document.documentElement;
    const observer = new ResizeObserver(() => {
      root.style.setProperty('--test-banner-height', `${String(element.offsetHeight)}px`);
    });
    observer.observe(element);
    return () => {
      observer.disconnect();
      root.style.removeProperty('--test-banner-height');
    };
  }, []);

  if (lock.isReal) {
    return null;
  }
  return (
    <div ref={banner} role="note" className={styles.banner}>
      Test version – share nothing private
    </div>
  );
}
