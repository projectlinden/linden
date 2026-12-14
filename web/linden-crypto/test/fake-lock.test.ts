import { describe, expect, it } from 'vitest';
import { UnknownFormatError } from '../src/circle-lock';
import { FakeLock } from '../src/fake-lock';

const CIRCLE_ID = '00000000-0000-4000-8000-000000000001';
const text = (value: string) => new TextEncoder().encode(value);

/** Only what the rest of the app relies on – the fake lock disappears with the swap (web app item 5). */
describe('FakeLock', () => {
  const lock = new FakeLock();

  it('puts format byte 0 in front of the readable bytes, and opens what it sealed', async () => {
    const plain = text('Family');

    const payload = await lock.seal(CIRCLE_ID, plain);

    expect(Array.from(payload)).toEqual([0, ...plain]);
    expect(await lock.open(CIRCLE_ID, payload)).toEqual(plain);
  });

  it('refuses any other format', async () => {
    await expect(lock.open(CIRCLE_ID, new Uint8Array([7, 1, 2]))).rejects.toThrow(UnknownFormatError);
  });

  it('never puts the bytes into the error', async () => {
    const secret = text('fake-secret-000');

    const error = await lock.open(CIRCLE_ID, new Uint8Array([7, ...secret])).catch((e: unknown) => e);

    const shown = `${String(error)} ${JSON.stringify(error)}`;
    expect(shown).not.toContain('fake-secret');
    expect(shown).not.toContain(Array.from(secret).join(','));
  });
});
