import styles from './AppWordmark.module.css';

/**
 * The wordmark's outlines – the glyphs of *Klön* in Nunito 800, in font units with the baseline at y = 0 and the K
 * from y = −714 to 9. Shared by {@link AppWordmark} and {@link AppLockup}, so the name is drawn in one place.
 */
export function WordmarkGlyphs() {
  return (
    <g className={styles.word} transform="scale(1 -1)">
      <path
        transform="translate(0 0)"
        d="M149 -9Q111 -9 91.0 12.0Q71 33 71 71V635Q71 673 91.0 693.5Q111 714 149 714Q186 714 206.0 693.5Q226 673 226 635V398H228L494 676Q511 694 529.5 703.5Q548 713 572 713Q607 713 622.5 695.0Q638 677 636.0 653.0Q634 629 614 608L380 368L628 103Q651 78 651.5 52.0Q652 26 634.5 8.5Q617 -9 583 -9Q554 -9 536.5 3.0Q519 15 498 38L228 322H226V71Q226 33 206.5 12.0Q187 -9 149 -9Z"
      />
      <path
        transform="translate(688 0)"
        d="M235 -11Q146 -11 102.0 38.5Q58 88 58 186V637Q58 675 77.5 694.5Q97 714 134 714Q170 714 189.5 694.5Q209 675 209 637V192Q209 151 226.5 131.5Q244 112 273 112Q281 112 288.0 113.0Q295 114 303 114Q319 116 325.5 104.5Q332 93 332 59Q332 29 320.0 13.5Q308 -2 283 -7Q273 -8 260.0 -9.5Q247 -11 235 -11Z"
      />
      <path
        transform="translate(1021 0)"
        d="M294 -11Q215 -11 156.5 20.0Q98 51 66.0 109.0Q34 167 34 246Q34 305 52.0 352.0Q70 399 104.5 432.5Q139 466 187.0 483.5Q235 501 294 501Q373 501 431.5 470.0Q490 439 522.5 382.0Q555 325 555 246Q555 186 536.5 139.0Q518 92 484.0 58.0Q450 24 401.5 6.5Q353 -11 294 -11ZM294 102Q327 102 351.0 118.0Q375 134 389.0 165.5Q403 197 403 246Q403 319 373.0 353.5Q343 388 294 388Q262 388 237.5 373.0Q213 358 199.5 326.5Q186 295 186 246Q186 173 216.0 137.5Q246 102 294 102ZM393 585Q359 585 340.5 603.5Q322 622 322 656Q322 690 340.5 708.0Q359 726 393 726Q427 726 445.0 708.0Q463 690 463 656Q463 622 445.0 603.5Q427 585 393 585ZM196 585Q162 585 143.5 603.5Q125 622 125 656Q125 690 143.5 708.0Q162 726 196 726Q230 726 248.0 708.0Q266 690 266 656Q266 622 248.0 603.5Q230 585 196 585Z"
      />
      <path
        transform="translate(1610 0)"
        d="M134 -9Q97 -9 77.5 11.0Q58 31 58 68V423Q58 460 77.5 479.5Q97 499 132 499Q168 499 187.0 479.5Q206 460 206 423V419Q228 454 264 475Q309 501 367 501Q426 501 464.0 478.5Q502 456 521.0 410.5Q540 365 540 295V68Q540 31 520.5 11.0Q501 -9 464 -9Q428 -9 408.5 11.0Q389 31 389 68V288Q389 339 370.5 361.5Q352 384 314 384Q266 384 237.5 354.0Q209 324 209 274V68Q209 -9 134 -9Z"
      />
    </g>
  );
}

interface AppWordmarkProps {
  /** Height in pixels – the width follows (the wordmark is about 2.9 times as wide as it is high). */
  readonly height?: number;
}

/**
 * The wordmark *Klön* (UX-017, changed 2027-01-01): Nunito 800 as outlines – no font to load. Its colour is the
 * `brand-wordmark` token: night blue on light, light night blue on dark. Read by screen readers as *"Klön"*. Always
 * with the ö – never "klon".
 */
export function AppWordmark({ height = 40 }: AppWordmarkProps) {
  return (
    <svg height={height} viewBox="0 -726 2150 737" role="img" aria-label="Klön">
      <WordmarkGlyphs />
    </svg>
  );
}
