import type { MemberToShow } from './hooks/useCircleMembers';
import type { ProfileToWrite } from './profile';

/**
 * The name and colour to copy into a new kreds: mine, from the oldest kreds where my name can be read – my own name,
 * never a nickname (that belongs to one kreds only). `null` when there is none: the screen asks for the name instead,
 * so nobody lands in a new kreds as "Member" without knowing.
 */
export function nameToCopy(
  memberListsOldestFirst: readonly (readonly MemberToShow[])[],
  myUserId: string,
): ProfileToWrite | null {
  for (const members of memberListsOldestFirst) {
    const me = members.find((member) => member.userId === myUserId);
    if (me?.ownName != null) {
      return { name: me.ownName, colour: me.colour };
    }
  }
  return null;
}
