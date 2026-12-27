/** One letter, with any accent marks that belong to it (an "Å" typed as "A" + ring stays one letter). */
const FIRST_LETTER = /\p{L}\p{M}*/u;

/**
 * The letters for a person's initials avatar (UX-014): the first letter of the first and the last name, in capitals.
 * Returns `null` when the name has no letters at all (e.g. only an emoji) – the avatar then shows the neutral shape.
 *
 * Every phone must get the same letters, so this uses no locale: `toUpperCase()`, not `toLocaleUpperCase()`.
 */
export function initialsFrom(name: string): string | null {
  const letters = name
    .normalize('NFC')
    .split(/\s+/u)
    .map((word) => FIRST_LETTER.exec(word)?.[0])
    .filter((letter) => letter !== undefined);

  const first = letters.at(0);
  const last = letters.at(-1);
  if (first === undefined || last === undefined) {
    return null;
  }
  return letters.length === 1 ? capital(first) : capital(first) + capital(last);
}

/** The capital of one letter – or the letter itself when its capital is more than one letter ("ß" → "SS"). */
function capital(letter: string): string {
  const upper = letter.toUpperCase();
  return upper.length === letter.length ? upper : letter;
}
