import { AppIcon } from '../AppIcon/AppIcon';
import { AppWordmark } from '../AppWordmark/AppWordmark';
import styles from './AppLockup.module.css';

/**
 * The logo with the name (UX-016, UX-017): the icon beside *Klön*, the K as tall as the icon.
 * Screen readers hear "Klön" once – the icon is decorative, the wordmark carries the name.
 */
export function AppLockup() {
  return (
    <div className={styles.lockup}>
      <span className={styles.icon}>
        <AppIcon size={40} decorative />
      </span>
      <span className={styles.wordmark}>
        <AppWordmark />
      </span>
    </div>
  );
}
