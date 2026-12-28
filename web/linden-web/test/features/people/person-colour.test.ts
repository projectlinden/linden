import { describe, expect, it } from 'vitest';
import { automaticColourFor } from '@/features/people/person-colour';

// Promise (UX-014): a person has the same automatic colour on every phone and in every browser. A change to the rule
// (or the order) would quietly recolour people on new phones only – nobody would notice on one screen (test rule 2).
// The expected colours were worked out separately, with Node's own SHA-256.
describe('automaticColourFor', () => {
  it.each([
    ['00000000-0000-4000-8000-000000000004', 'moss'],
    ['00000000-0000-4000-8000-000000000001', 'fjord'],
    ['00000000-0000-4000-8000-000000000017', 'birch'],
    ['00000000-0000-4000-8000-000000000000', 'heather'],
    ['00000000-0000-4000-8000-000000000014', 'lingonberry'],
    ['00000000-0000-4000-8000-000000000010', 'cloudberry'],
    ['00000000-0000-4000-8000-000000000008', 'sea'],
    ['00000000-0000-4000-8000-000000000002', 'granite'],
  ])('%s → %s', async (userId, colour) => {
    expect(await automaticColourFor(userId)).toBe(colour);
  });

  it('gives the same colour for the id in capitals', async () => {
    const userId = 'abcdef00-0000-4000-8000-00000000abcd';
    expect(await automaticColourFor(userId.toUpperCase())).toBe(await automaticColourFor(userId));
  });
});
