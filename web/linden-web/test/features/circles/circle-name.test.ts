import { describe, expect, it } from 'vitest';
import { circleNameToBytes, isSameCircleName, readCircleName } from '@/features/circles/circle-name';

function bytesOf(text: string): Uint8Array {
  return new TextEncoder().encode(text);
}

// Promise: a kreds name written by our app reads back as written (test rule 4, the normal case).
describe('circleNameToBytes and readCircleName', () => {
  it('reads back what this phone wrote', () => {
    const bytes = circleNameToBytes('  Family 👨‍👩‍👧 ');

    expect(new TextDecoder().decode(bytes)).toBe('{"v":1,"name":"Family 👨‍👩‍👧"}');
    expect(readCircleName(bytes)).toBe('Family 👨‍👩‍👧');
  });

  it('refuses to write a name without anything visible', () => {
    expect(() => circleNameToBytes(' \u202E ')).toThrow();
  });
});

// Promise: a kreds name from another phone – maybe not our app – never crashes this phone and never shows a name that
// looks like something else (test rule 1). The general cases (too big, not UTF-8, not an object) are proven once, in
// profile.test.ts, through the same reader.
describe('readCircleName with foreign content', () => {
  it.each([
    ['an unknown version', '{"v":2,"name":"Family"}'],
    ['a name that is not text', '{"v":1,"name":["Family"]}'],
    ['a name with nothing visible', '{"v":1,"name":"\\u200B\\u202E"}'],
    ['broken JSON', '{"v":1,"name":"Family"'],
  ])('shows %s as nothing (null)', (_, json) => {
    expect(readCircleName(bytesOf(json))).toBeNull();
  });

  it('cleans and cuts the name again', () => {
    const json = JSON.stringify({ v: 1, name: `Fam\u202Eylim ${'x'.repeat(50)}` });

    expect(readCircleName(bytesOf(json))).toBe(`Famylim ${'x'.repeat(32)}`);
  });
});

// Promise: one person never has two kredse whose names look the same (decided 2027-01-02). An invisible character
// would slip past unnoticed and give two identical chips (test rule 2).
describe('isSameCircleName', () => {
  it('treats names that look the same as the same name – case, spaces and invisible characters', () => {
    expect(isSameCircleName('Friends', 'friends')).toBe(true);
    expect(isSameCircleName('Friends', '  Friends ')).toBe(true);
    expect(isSameCircleName('Friends', 'Fri\u200Bends')).toBe(true);
    expect(isSameCircleName('Familie', 'Família')).toBe(false);
  });
});
