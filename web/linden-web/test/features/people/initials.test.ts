import { describe, expect, it } from 'vitest';
import { initialsFrom } from '@/features/people/initials';

// Promise (UX-014): the letters on a person's avatar always come from the name next to it, by one rule – the same on
// every phone. A wrong letter is easy to miss on one screen (test rule 2).
describe('initialsFrom', () => {
  it.each([
    ['Anne Jensen', 'AJ'],
    ['Lars', 'L'],
    ['Anne Marie Jensen', 'AJ'],
    ['Anne-Marie Jensen', 'AJ'],
    ['Øyvind Ås', 'ØÅ'],
    ['  anne   jensen  ', 'AJ'],
    ['Lars 🎣', 'L'],
  ])('%s → %s', (name, initials) => {
    expect(initialsFrom(name)).toBe(initials);
  });

  it('takes exactly one letter per name, even when its capital is two letters', () => {
    expect(initialsFrom('ßophie Jensen')).toBe('ßJ');
  });

  it('keeps an accented letter typed as letter + mark as one letter', () => {
    expect(initialsFrom('A\u030Asa Berg')).toBe('ÅB');
  });

  it('returns null for a name without letters, so the avatar shows the neutral shape', () => {
    expect(initialsFrom('👨‍👩‍👧')).toBeNull();
    expect(initialsFrom('   ')).toBeNull();
  });
});
