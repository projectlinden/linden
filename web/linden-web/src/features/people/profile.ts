import { cleanName } from '../../sealed/clean-name';
import { ownField, readSealedObject, sealedJsonBytes } from '../../sealed/sealed-json';
import type { PersonColour } from '../../ui/Avatar/Avatar';
import { automaticColourFor, isPersonColour } from './person-colour';

/** The version of what is inside a sealed profile – separate from the lock's own format byte. */
const PROFILE_VERSION = 1;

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
  return sealedJsonBytes({ v: PROFILE_VERSION, name, nickname: null, picture: null, colour: profile.colour });
}

/**
 * Reads opened profile bytes written by another phone – maybe not by our app. Never throws: anything that isn't a
 * profile we understand shows as "Member" on the person's automatic colour. Only the expected fields are read, into
 * a fresh object.
 */
export async function readProfile(bytes: Uint8Array, userId: string): Promise<ProfileToShow> {
  const fields = readSealedObject(bytes);
  const name = fields === null ? undefined : ownField(fields, 'name');

  if (fields === null || ownField(fields, 'v') !== PROFILE_VERSION || typeof name !== 'string') {
    return { name: null, nickname: null, colour: await automaticColourFor(userId) };
  }

  const nickname = ownField(fields, 'nickname');
  const colour = ownField(fields, 'colour');
  return {
    name: cleanName(name),
    nickname: typeof nickname === 'string' ? cleanName(nickname) : null,
    colour: isPersonColour(colour) ? colour : await automaticColourFor(userId),
  };
}
