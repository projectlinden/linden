import { cleanName } from '../../sealed/clean-name';
import { ownField, readSealedObject, sealedJsonBytes } from '../../sealed/sealed-json';

/** The version of what is inside a sealed kreds name – separate from the lock's own format byte. */
const CIRCLE_NAME_VERSION = 1;

/**
 * The bytes to seal for a kreds name: JSON as UTF-8, `{"v":1,"name":"Family"}`.
 * Throws when the name has nothing visible – the screen never lets that through, so it is a bug.
 */
export function circleNameToBytes(typed: string): Uint8Array {
  const name = cleanName(typed);
  if (name === null) {
    throw new Error('A kreds name needs something visible in it.');
  }
  return sealedJsonBytes({ v: CIRCLE_NAME_VERSION, name });
}

/**
 * Reads an opened kreds name written by another phone – maybe not by our app. Never throws: `null` when there is no
 * name we understand (the screen says "Can't be shown on this phone").
 */
export function readCircleName(bytes: Uint8Array): string | null {
  const fields = readSealedObject(bytes);
  if (fields === null || ownField(fields, 'v') !== CIRCLE_NAME_VERSION) {
    return null;
  }
  const name = ownField(fields, 'name');
  return typeof name === 'string' ? cleanName(name) : null;
}

/**
 * Whether two kreds names would look the same – so one person never gets two chips that can't be told apart
 * (decided by the user 2027-01-02). Both are cleaned first (invisible characters, extra spaces); then case doesn't
 * count, accents do: *Friends* = *friends*, *Familie* ≠ *Família*.
 */
export function isSameCircleName(one: string, other: string): boolean {
  const cleanOne = cleanName(one);
  const cleanOther = cleanName(other);
  return (
    cleanOne !== null &&
    cleanOther !== null &&
    cleanOne.localeCompare(cleanOther, undefined, { sensitivity: 'accent' }) === 0
  );
}
