/**
 * The first byte of every sealed payload says which format follows.
 * The server stores it but never reads it; the members' phones decide how to open the rest.
 * Only a lock writes or reads it – never the code that calls the lock.
 */
export const PayloadFormat = {
  /** No encryption at all – the fake lock. Local builds only; the real lock refuses it. */
  FakeLock: 0,
} as const;

export type PayloadFormat = (typeof PayloadFormat)[keyof typeof PayloadFormat];

/**
 * The one door the app uses to seal and open data for a circle (web app item 5, ADR-0001).
 *
 * Two implementations: the fake lock now (local builds only), the real MLS lock after the swap.
 * Screens only ever see this interface, so the swap changes one file in the web app.
 */
export interface CircleLock {
  /** False for the fake lock – the app then shows the test banner (UX-007). */
  readonly isReal: boolean;

  /**
   * Seals `plain` for the members of `circleId`.
   * The result starts with the format byte – callers never write it themselves.
   * Always returns a new array; `plain` is never changed or kept.
   */
  seal(circleId: string, plain: Uint8Array): Promise<Uint8Array>;

  /**
   * Opens a payload sealed for `circleId`, after checking its format byte.
   *
   * @throws UnknownFormatError – the payload is empty, or its format is not one this lock accepts
   *   (the real lock will refuse the fake lock's format 0).
   * @throws CannotOpenError – the format is right, but this device cannot open it.
   */
  open(circleId: string, payload: Uint8Array): Promise<Uint8Array>;
}

/** The payload is empty, or starts with a format this lock does not accept. Never carries the bytes. */
export class UnknownFormatError extends Error {
  override readonly name = 'UnknownFormatError';
  /** The format byte that was found – `undefined` for an empty payload. A version number, never content. */
  readonly format: number | undefined;

  constructor(format: number | undefined) {
    super(format === undefined ? 'The payload is empty' : `Unknown payload format ${String(format)}`);
    this.format = format;
  }
}

/** The format is right, but this device cannot open the payload. Never carries the bytes. */
export class CannotOpenError extends Error {
  override readonly name = 'CannotOpenError';

  constructor() {
    super('This payload cannot be opened on this device');
  }
}
