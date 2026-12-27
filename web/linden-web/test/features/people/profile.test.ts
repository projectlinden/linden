import { describe, expect, it } from 'vitest';
import { profileToBytes, readProfile } from '@/features/people/profile';

const USER_ID = '00000000-0000-4000-8000-000000000004'; // automatic colour: moss (person-colour.test.ts)
const AS_MEMBER = { name: null, nickname: null, colour: 'moss' };

function bytesOf(text: string): Uint8Array {
  return new TextEncoder().encode(text);
}

// Promise: a profile written by our app reads back as written (test rule 4, the normal case).
describe('profileToBytes and readProfile', () => {
  it('reads back what this phone wrote', async () => {
    const bytes = profileToBytes({ name: '  Anne   Jensen ', colour: 'fjord' });

    expect(new TextDecoder().decode(bytes)).toBe(
      '{"v":1,"name":"Anne Jensen","nickname":null,"picture":null,"colour":"fjord"}',
    );
    expect(await readProfile(bytes, USER_ID)).toEqual({ name: 'Anne Jensen', nickname: null, colour: 'fjord' });
  });

  it('refuses to write a profile without a visible name', () => {
    expect(() => profileToBytes({ name: ' \u200B ', colour: 'fjord' })).toThrow();
  });
});

// Promise: a profile from another phone – maybe not our app – never crashes this phone and never shows more than a
// name and a known colour (test rule 1).
describe('readProfile with foreign content', () => {
  it.each([
    ['an unknown version', '{"v":2,"name":"Anne","colour":"fjord"}'],
    ['no version', '{"name":"Anne","colour":"fjord"}'],
    ['no name', '{"v":1,"colour":"fjord"}'],
    ['a name that is not text', '{"v":1,"name":{"first":"Anne"},"colour":"fjord"}'],
    ['broken JSON', '{"v":1,"name":"Anne"'],
    ['JSON that is not an object', '["Anne"]'],
    ['JSON null', 'null'],
    ['too many bytes', `{"v":1,"name":"Anne","pad":"${'x'.repeat(4096)}"}`],
    ['deep nesting', '['.repeat(2000) + ']'.repeat(2000)],
  ])('shows %s as Member on the automatic colour', async (_, json) => {
    expect(await readProfile(bytesOf(json), USER_ID)).toEqual(AS_MEMBER);
  });

  it('shows bytes that are not UTF-8 as Member on the automatic colour', async () => {
    expect(await readProfile(new Uint8Array([0x7b, 0xff, 0xfe, 0x7d]), USER_ID)).toEqual(AS_MEMBER);
  });
});

describe('readProfile with hostile fields', () => {
  it('never lets __proto__ reach an object of the app', async () => {
    const shown = await readProfile(
      bytesOf('{"v":1,"name":"Anne","colour":"fjord","__proto__":{"admin":true}}'),
      USER_ID,
    );

    expect(shown).toEqual({ name: 'Anne', nickname: null, colour: 'fjord' });
    expect(Object.getPrototypeOf(shown)).toBe(Object.prototype);
    expect(({} as Record<string, unknown>)['admin']).toBeUndefined();
  });

  it('uses the automatic colour for an unknown colour id and ignores an unknown picture', async () => {
    const json = '{"v":1,"name":"Anne","nickname":null,"picture":"dragon","colour":"#ff0000"}';

    expect(await readProfile(bytesOf(json), USER_ID)).toEqual({ name: 'Anne', nickname: null, colour: 'moss' });
  });
});

describe('readProfile with a dirty name', () => {
  it('cleans and cuts the name and the nickname again', async () => {
    const json = JSON.stringify({ v: 1, name: 'Fam\u202Eylim', nickname: `  ${'a'.repeat(50)}`, colour: 'sea' });

    expect(await readProfile(bytesOf(json), USER_ID)).toEqual({
      name: 'Famylim',
      nickname: 'a'.repeat(40),
      colour: 'sea',
    });
  });

  it('shows a name with nothing visible as Member, keeping its colour', async () => {
    const json = '{"v":1,"name":"\\u200B \\u202E","nickname":"","colour":"sea"}';

    expect(await readProfile(bytesOf(json), USER_ID)).toEqual({ name: null, nickname: null, colour: 'sea' });
  });
});
