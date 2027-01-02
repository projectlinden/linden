import { describe, expect, it } from 'vitest';
import type { MemberToShow } from '@/features/people/hooks/useCircleMembers';
import { nameToCopy } from '@/features/people/name-to-copy';

// Promise: in a new kreds you show up with your own name – never someone else's, never a nickname meant for one other
// kreds. Both would be wrong quietly, in front of a whole kreds (test rule 2).
const ME = '00000000-0000-4000-8000-00000000000a';
const ANNE = '00000000-0000-4000-8000-00000000000b';

const member = (userId: string, fields: Partial<MemberToShow>): MemberToShow => ({
  userId,
  role: 'member',
  joinedAt: '2026-12-01T10:00:00Z',
  name: null,
  ownName: null,
  initials: null,
  colour: 'granite',
  ...fields,
});

describe('nameToCopy', () => {
  it("copies my own name and colour from my oldest kreds, never someone else's", () => {
    const oldest = [
      member(ANNE, { name: 'Anne', ownName: 'Anne', colour: 'heather' }),
      member(ME, { name: 'Erik', ownName: 'Erik', colour: 'fjord' }),
    ];
    const newer = [member(ME, { name: 'Erik H', ownName: 'Erik H', colour: 'moss' })];
    expect(nameToCopy([oldest, newer], ME)).toEqual({ name: 'Erik', colour: 'fjord' });
  });

  it("skips a kreds where my name can't be read and takes the next one", () => {
    const unreadable = [member(ME, {})]; // no profile, or one this phone can't open
    const readable = [member(ME, { name: 'Erik', ownName: 'Erik', colour: 'fjord' })];
    expect(nameToCopy([unreadable, readable], ME)).toEqual({ name: 'Erik', colour: 'fjord' });
  });

  it('returns null when I have no name anywhere, so the screen asks for it', () => {
    expect(nameToCopy([[member(ME, {})], [member(ANNE, { name: 'Anne', ownName: 'Anne' })]], ME)).toBeNull();
    expect(nameToCopy([], ME)).toBeNull();
  });

  it('takes my own name, not my nickname in that kreds', () => {
    const withNickname = [member(ME, { name: 'Far', ownName: 'Erik', colour: 'fjord' })];
    expect(nameToCopy([withNickname], ME)).toEqual({ name: 'Erik', colour: 'fjord' });
  });
});
