import type { PersonColour } from '../../ui/Avatar/Avatar';
import { cleanName } from './clean-name';
import { automaticColourFor, isPersonColour } from './person-colour';

/** The version of what is inside a sealed profile – separate from the lock's own format byte. */
const PROFILE_VERSION = 1;

/** The server refuses bigger profiles; a bigger one on this phone didn't come through our server. */
const MAX_PROFILE_BYTES = 4096;

/** What this phone writes into a profile. The nickname and picture come later (UX-013, UX-014's picker). */
export interface ProfileToWrite {
  readonly name: string;
  readonly colour: PersonColour;
}

/**
 * A profile as this phone shows it, after every check. `name` is `null` when there is no name to show (the screen
 * says "Member"); `nickname` is the name in this kreds, if the person gave one.
 */
export interface ProfileToShow {
  readonly name: string | null;
  readonly nickname: string | null;
  readonly colour: PersonColour;
}

/**
 * The bytes to seal for a profile: JSON as UTF-8, `{"v":1,"name":…,"nickname":null,"picture":null,"colour":…}`.
 * Throws when the name has nothing visible – the screen never lets that through, so it is a bug.
 */
export function profileToBytes(profile: ProfileToWrite): Uint8Array {
  const name = cleanName(profile.name);
  if (name === null) {
    throw new Error('A profile needs a name with something visible in it.');
  }
  const json = JSON.stringify({ v: PROFILE_VERSION, name, nickname: null, picture: null, colour: profile.colour });
  return new TextEncoder().encode(json);
}

/**
 * Reads opened profile bytes written by another phone – maybe not by our app. Never throws: anything that isn't a
 * profile we understand shows as "Member" on the person's automatic colour.
 *
 * Only the expected fields are read, into a fresh object; the parsed JSON itself is never copied or merged anywhere,
 * so a field like `__proto__` can't reach the app's objects.
 */
export async function readProfile(bytes: Uint8Array, userId: string): Promise<ProfileToShow> {
  const fields = parseObject(bytes);
  const name = fields === null ? undefined : field(fields, 'name');

  if (fields === null || field(fields, 'v') !== PROFILE_VERSION || typeof name !== 'string') {
    return { name: null, nickname: null, colour: await automaticColourFor(userId) };
  }

  const nickname = field(fields, 'nickname');
  const colour = field(fields, 'colour');
  return {
    name: cleanName(name),
    nickname: typeof nickname === 'string' ? cleanName(nickname) : null,
    colour: isPersonColour(colour) ? colour : await automaticColourFor(userId),
  };
}

/** The bytes as a plain JSON object, or `null` for anything else (too big, not UTF-8, not JSON, not an object). */
function parseObject(bytes: Uint8Array): object | null {
  if (bytes.length > MAX_PROFILE_BYTES) {
    return null;
  }
  try {
    const parsed: unknown = JSON.parse(new TextDecoder('utf-8', { fatal: true }).decode(bytes));
    return typeof parsed === 'object' && parsed !== null && !Array.isArray(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

/** One field of the object itself – never one it inherits. */
function field(fields: object, key: string): unknown {
  return Object.hasOwn(fields, key) ? (fields as Record<string, unknown>)[key] : undefined;
}
