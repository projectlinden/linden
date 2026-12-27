import { describe, expect, it } from 'vitest';
import { cleanName, MAX_NAME_LENGTH } from '@/features/people/clean-name';

// Promise: a name shows what it says. Nobody can make a name look like something else with invisible characters, two
// names that look the same are the same, and no name grows past 40 visible characters – on the phone that writes it
// and on the phone that reads it (test rule 1).
describe('cleanName', () => {
  it('makes an ö typed as o + dots the same as a typed ö', () => {
    expect(cleanName('Bjo\u0308rn')).toBe('Björn');
  });

  it('removes the characters that reverse the text direction', () => {
    // Shown as "Family", but stored as "Fam" + a right-to-left override + "ylim".
    expect(cleanName('Fam\u202Eylim\u202C')).toBe('Famylim');
    expect(cleanName('Anne\u2067 Jensen\u2069')).toBe('Anne Jensen');
  });

  it('removes zero-width spaces but keeps the joiner inside an emoji', () => {
    expect(cleanName('An\u200Bne')).toBe('Anne');
    expect(cleanName('Family 👨‍👩‍👧')).toBe('Family 👨‍👩‍👧');
  });

  it('turns every kind of whitespace into one space and trims it', () => {
    expect(cleanName('  Anne \t\n\u00A0 Jensen  ')).toBe('Anne Jensen');
  });

  it('cuts to 40 visible characters, counting an emoji as one', () => {
    const long = 'a'.repeat(MAX_NAME_LENGTH - 1) + '👨‍👩‍👧' + 'b';
    expect(cleanName(long)).toBe('a'.repeat(MAX_NAME_LENGTH - 1) + '👨‍👩‍👧');
  });

  it('returns null when nothing visible is left', () => {
    expect(cleanName('')).toBeNull();
    expect(cleanName(' \t ')).toBeNull();
    expect(cleanName('\u200B\u202E\u200D')).toBeNull();
  });
});
