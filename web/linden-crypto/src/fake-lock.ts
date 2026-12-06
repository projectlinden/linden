import { type CircleLock, PayloadFormat, UnknownFormatError } from './circle-lock';

/**
 * The text the build check searches for (web app item 5, point 5). If it is in a production build, the fake lock is
 * in it – and CI turns red.
 */
export const FAKE_LOCK_MARKER = 'FAKE-LOCK-DO-NOT-SHIP';

/**
 * The fake lock – it seals nothing. LOCAL BUILDS ONLY (web app item 5, point 2).
 *
 * It puts the format byte 0 in front of the bytes and leaves them readable on purpose, so the data flow can be
 * followed into Bruno and Postgres. Never in a production build: the web app only reaches it through
 * `linden-crypto/fake-lock`, and CI searches every production build for {@link FAKE_LOCK_MARKER}.
 */
export class FakeLock implements CircleLock {
  readonly isReal = false;
  /** Read at runtime, so a bundler that keeps the class also keeps the marker. */
  readonly marker = FAKE_LOCK_MARKER;

  seal(_circleId: string, plain: Uint8Array): Promise<Uint8Array> {
    const payload = new Uint8Array(plain.length + 1);
    payload[0] = PayloadFormat.FakeLock;
    payload.set(plain, 1);
    return Promise.resolve(payload);
  }

  open(_circleId: string, payload: Uint8Array): Promise<Uint8Array> {
    const format = payload[0];
    if (format !== PayloadFormat.FakeLock) {
      return Promise.reject(new UnknownFormatError(format));
    }
    return Promise.resolve(payload.slice(1));
  }
}
