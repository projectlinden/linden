/**
 * linden-crypto – the app's only door to encryption (ADR-0001).
 *
 * Only this package may ever import the MLS library. The app sees this file and nothing else
 * (the "exports" field in package.json). Runs on the phone – never on the server.
 */

/**
 * The first byte of every sealed payload says which format follows.
 * The server stores it but never reads it; the members' phones decide how to open the rest.
 */
export const PayloadFormat = {
  /** No encryption at all – the fake lock. Local development builds only. */
  FakeLock: 0,
} as const;

export type PayloadFormat = (typeof PayloadFormat)[keyof typeof PayloadFormat];

export type { CircleLock } from './circle-lock';
export { CannotOpenError, UnknownFormatError } from './circle-lock';
