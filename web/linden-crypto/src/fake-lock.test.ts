import { describe, expect, it } from 'vitest';
import { UnknownFormatError } from './circle-lock';
import { FakeLock } from './fake-lock';

const CIRCLE_ID = '00000000-0000-4000-8000-000000000001';
const text = (value: string) => new TextEncoder().encode(value);

describe('FakeLock', () => {
  const lock = new FakeLock();

  it('puts the fake-lock format byte 0 in front of the bytes, which stay readable', async () => {
    const payload = await lock.seal(CIRCLE_ID, text('Family'));

    expect(Array.from(payload)).toEqual([0, ...text('Family')]);
  });

  it('opens what it sealed', async () => {
    const plain = text('Anne Jensen');

    const opened = await lock.open(CIRCLE_ID, await lock.seal(CIRCLE_ID, plain));

    expect(opened).toEqual(plain);
  });

  it('seals and opens empty content', async () => {
    const payload = await lock.seal(CIRCLE_ID, new Uint8Array());

    expect(Array.from(payload)).toEqual([0]);
    expect(await lock.open(CIRCLE_ID, payload)).toEqual(new Uint8Array());
  });

  it('seal returns a copy – changing the input afterwards changes nothing', async () => {
    const plain = text('abc');
    const payload = await lock.seal(CIRCLE_ID, plain);

    plain[0] = 0x7a;

    expect(Array.from(payload)).toEqual([0, ...text('abc')]);
  });

  it('open returns a copy – changing the result changes nothing', async () => {
    const payload = await lock.seal(CIRCLE_ID, text('abc'));
    const opened = await lock.open(CIRCLE_ID, payload);

    opened[0] = 0x7a;

    expect(Array.from(payload)).toEqual([0, ...text('abc')]);
  });

  it('refuses an empty payload', async () => {
    const error = await lock.open(CIRCLE_ID, new Uint8Array()).catch((e: unknown) => e);

    expect(error).toBeInstanceOf(UnknownFormatError);
    expect((error as UnknownFormatError).format).toBeUndefined();
  });

  it('refuses any other format – and the error never carries the bytes', async () => {
    const secret = text('fake-secret-000');
    const error = await lock.open(CIRCLE_ID, new Uint8Array([7, ...secret])).catch((e: unknown) => e);

    expect(error).toBeInstanceOf(UnknownFormatError);
    expect((error as UnknownFormatError).format).toBe(7);
    const shown = `${String(error)} ${JSON.stringify(error)}`;
    expect(shown).not.toContain('fake-secret');
    expect(shown).not.toContain(Array.from(secret).join(','));
  });

  it('says it is not real, so the app shows the test banner', () => {
    expect(lock.isReal).toBe(false);
  });
});
