import { cleanText } from '../../sealed/clean-text';
import { ownField, readSealedObject, sealedJsonBytes } from '../../sealed/sealed-json';

/** The version of what is inside a sealed glimt – separate from the lock's own format byte. */
const GLIMT_VERSION = 1;

/**
 * The most a sealed glimt may be – the server's limit (decided 2026-12-31). The opened bytes are at least the lock's
 * format byte smaller.
 */
export const MAX_SEALED_GLIMT_BYTES = 64 * 1024;

/** What a glimt holds that the phone shows – text only until photos come. */
export interface GlimtContent {
  readonly text: string;
}

/**
 * The bytes to seal for a glimt: JSON as UTF-8, `{"v":1,"text":"…","mentions":[]}`. `mentions` is always there and
 * empty for now (SEC-016 point 5 – the format never has to change when mentions arrive). Throws when the text has
 * nothing visible – the screen never lets that through, so it is a bug.
 */
export function glimtToBytes(typed: string): Uint8Array {
  const text = cleanText(typed);
  if (text === null) {
    throw new Error('A glimt needs something visible in it.');
  }
  return sealedJsonBytes({ v: GLIMT_VERSION, text, mentions: [] });
}

/**
 * Whether the text fits in one glimt once sealed – checked on the phone before sending, so the server's 413 is never
 * the first to say so. One byte is left for the lock's format byte.
 */
export function fitsInOneGlimt(typed: string): boolean {
  const text = cleanText(typed);
  return text !== null && glimtToBytes(text).length < MAX_SEALED_GLIMT_BYTES;
}

/**
 * Reads an opened glimt written by another phone – maybe not by our app. Never throws: `null` when there is nothing we
 * understand (the card says "This glimt can't be shown on this phone").
 */
export function readGlimt(bytes: Uint8Array): GlimtContent | null {
  const fields = readSealedObject(bytes, MAX_SEALED_GLIMT_BYTES);
  if (fields === null || ownField(fields, 'v') !== GLIMT_VERSION) {
    return null;
  }
  const text = ownField(fields, 'text');
  const cleaned = typeof text === 'string' ? cleanText(text) : null;
  return cleaned === null ? null : { text: cleaned };
}
