import { LogoMark } from '../AppIcon/AppIcon';
import { WordmarkGlyphs } from '../AppWordmark/AppWordmark';
import styles from './AppLockup.module.css';

/**
 * The logo with the name (UX-016, UX-017 – changed 2027-01-01): the icon beside *Klön*, the icon as tall as the K, as
 * in the delivered lockup. One drawing in font units: the icon fills y −714 to 9 (the K's height), the name starts at
 * x 854. Screen readers hear "Klön" once.
 */
export function AppLockup() {
  return (
    <svg className={styles.lockup} viewBox="0 -726 3005 737" role="img" aria-label="Klön">
      <svg x="0" y="-714" width="723" height="723" viewBox="0 0 100 100" aria-hidden="true">
        <LogoMark small={false} />
      </svg>
      <g transform="translate(854.44 0)">
        <WordmarkGlyphs />
      </g>
    </svg>
  );
}
