import { queryOptions, useQueries, useQuery } from '@tanstack/react-query';
import type { CircleLock } from 'linden-crypto';
import type { ApiClient } from '../../../api/api-client';
import { useApi } from '../../../api/api-context';
import { base64ToBytes } from '../../../api/base64';
import { useLock } from '../../../lock/lock-context';
import type { PersonColour } from '../../../ui/Avatar/Avatar';
import { initialsFrom } from '../initials';
import { automaticColourFor } from '../person-colour';
import { readProfile } from '../profile';

interface MemberResponse {
  readonly userId: string;
  readonly role: string;
  readonly joinedAt: string;
  /** The sealed profile, Base64 – `null` until the member has saved one (shown as "Member"). */
  readonly profile: string | null;
}

interface MemberListResponse {
  readonly members: readonly MemberResponse[];
}

/** A member as this phone shows them: the name from their sealed profile, or `null` ("Member"), and their face. */
export interface MemberToShow {
  readonly userId: string;
  /** `owner` – they started the kreds (or it was handed to them); `member` otherwise. */
  readonly role: string;
  /** When they joined the kreds, ISO 8601 – for "the three who joined earliest". */
  readonly joinedAt: string;
  readonly name: string | null;
  /** The name they chose for every kreds – without a nickname for this one. What gets copied into a new kreds. */
  readonly ownName: string | null;
  readonly initials: string | null;
  readonly colour: PersonColour;
}

/**
 * The members of one kreds, their profiles opened on this phone. A profile that is missing or can't be opened shows as
 * "Member" on the person's automatic colour – it never hides the others.
 */
export function useCircleMembers(circleId: string | undefined) {
  const api = useApi();
  const lock = useLock();
  return useQuery({ ...circleMembersQuery(api, lock, circleId ?? ''), enabled: circleId !== undefined });
}

/**
 * The members of several kredse at once – for Stuen's *All*, where glimt from every kreds show their author:
 * `byCircle` maps circle id → user id → member; a kreds whose list failed is missing from it. `pending` while any list
 * is still on its way.
 */
export function useMembersOfCircles(circleIds: readonly string[]) {
  const api = useApi();
  const lock = useLock();
  return useQueries({
    queries: circleIds.map((circleId) => circleMembersQuery(api, lock, circleId)),
    combine: (results) => ({
      pending: results.some((result) => result.isPending),
      byCircle: new Map(
        results.flatMap((result, index) =>
          result.data === undefined
            ? []
            : [[circleIds[index] ?? '', new Map(result.data.map((member) => [member.userId, member]))] as const],
        ),
      ),
    }),
  });
}

/** One kreds's member list – shared by the hooks, so they fill the same cache. */
export function circleMembersQuery(api: ApiClient, lock: CircleLock, circleId: string) {
  return queryOptions({
    queryKey: ['circles', circleId, 'members'],
    queryFn: async ({ signal }): Promise<readonly MemberToShow[]> => {
      const answer = await api.request<MemberListResponse>(`/api/v1/circles/${encodeURIComponent(circleId)}/members`, {
        signal,
      });
      return Promise.all(answer.members.map((member) => memberToShow(lock, circleId, member)));
    },
  });
}

async function memberToShow(lock: CircleLock, circleId: string, member: MemberResponse): Promise<MemberToShow> {
  if (member.profile === null) {
    return asMember(member);
  }
  try {
    const profile = await readProfile(await lock.open(circleId, base64ToBytes(member.profile)), member.userId);
    const name = profile.nickname ?? profile.name;
    return {
      userId: member.userId,
      role: member.role,
      joinedAt: member.joinedAt,
      name,
      ownName: profile.name,
      initials: name === null ? null : initialsFrom(name),
      colour: profile.colour,
    };
  } catch {
    return asMember(member);
  }
}

/** "Member" on the person's automatic colour – a missing profile, or one this phone can't open. */
async function asMember(member: MemberResponse): Promise<MemberToShow> {
  return {
    userId: member.userId,
    role: member.role,
    joinedAt: member.joinedAt,
    name: null,
    ownName: null,
    initials: null,
    colour: await automaticColourFor(member.userId),
  };
}
