import type { PersonColour } from '../../ui/Avatar/Avatar';

/**
 * The order the automatic colour picks from (UX-014). Never reorder or rename: a person's automatic colour is its
 * position in this list, and the names are the colour ids stored in sealed profiles.
 */
const AUTOMATIC_COLOUR_ORDER: readonly PersonColour[] = [
  'moss',
  'fjord',
  'birch',
  'heather',
  'lingonberry',
  'cloudberry',
  'sea',
  'granite',
];

/** Whether a value read from a profile is one of the 8 colour ids – never a hex code or free text. */
export function isPersonColour(value: unknown): value is PersonColour {
  return typeof value === 'string' && (AUTOMATIC_COLOUR_ORDER as readonly string[]).includes(value);
}

/**
 * A person's automatic colour, worked out from their user id – the same on every phone and in every browser:
 * SHA-256 of the id (lower case, as UTF-8), the first byte modulo 8, picked from the fixed order above.
 *
 * Needs WebCrypto, which browsers only offer on HTTPS or localhost – the same as the login (PKCE) needs.
 */
export async function automaticColourFor(userId: string): Promise<PersonColour> {
  const bytes = new TextEncoder().encode(userId.toLowerCase());
  const hash = new Uint8Array(await crypto.subtle.digest('SHA-256', bytes));
  const firstByte = hash[0] ?? 0;
  return AUTOMATIC_COLOUR_ORDER[firstByte % AUTOMATIC_COLOUR_ORDER.length] ?? 'granite';
}
