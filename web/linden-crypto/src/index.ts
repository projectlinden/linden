/**
 * linden-crypto – the app's only door to encryption (ADR-0001).
 *
 * Only this package may ever import the MLS library. The app sees this file and nothing else
 * (the "exports" field in package.json) – except the fake lock, which has its own entry
 * (`linden-crypto/fake-lock`) so that a production build can be proven not to contain it.
 * Runs on the phone – never on the server.
 */

export type { CircleLock } from './circle-lock';
export { CannotOpenError, PayloadFormat, UnknownFormatError } from './circle-lock';
