import { useAuth } from '../../auth/auth-context';
import { shortEmail } from '../../features/account/short-email';
import { useMe } from '../../features/account/hooks/useMe';
import { useCircleNames } from '../../features/circles/hooks/useCircleNames';
import { type CircleSummary, useMyCircles } from '../../features/circles/hooks/useMyCircles';
import { type MemberToShow, useMembersOfCircles } from '../../features/people/hooks/useCircleMembers';
import { AppLayout } from '../../ui/AppLayout/AppLayout';
import { Avatar } from '../../ui/Avatar/Avatar';
import { AvatarCluster } from '../../ui/AvatarCluster/AvatarCluster';
import { BackLink } from '../../ui/BackLink/BackLink';
import { Button } from '../../ui/Button/Button';
import { Icon } from '../../ui/Icon/Icon';
import { ListActionRow, ListCard, ListRow } from '../../ui/ListCard/ListCard';
import { SoonLabel } from '../../ui/SoonLabel/SoonLabel';
import styles from './You.module.css';

const MAX_FACES = 3;

/**
 * You (UX-011, the design of 2026-12-27): your face and name, your kredse, People, Settings, Help and Log out.
 * What isn't built yet shows where the design puts it, with the quiet *soon* label and no › (decided 2027-01-02).
 */
export function You() {
  const { state, logout } = useAuth();
  const me = useMe();
  const circles = useMyCircles();
  const circleList = circles.data ?? [];
  const names = useCircleNames(circles.data);
  const members = useMembersOfCircles(circleList.map((circle) => circle.id));
  const myUserId = me.data?.userId;

  const myself = myUserId === undefined ? undefined : findMe(circleList, members.byCircle, myUserId);
  const email = state.status === 'logged-in' ? state.person.email : undefined;
  const others = myUserId === undefined ? [] : everyoneElse(members.byCircle, myUserId);

  return (
    <AppLayout>
      <div className={styles.page}>
        <BackLink to="/stuen" label="Stuen" />

        <header className={styles.who}>
          <span className={styles.face}>
            <Avatar initials={myself?.initials ?? ''} colour={myself?.colour ?? 'granite'} />
          </span>
          {myself?.ownName != null && <h1 className={styles.name}>{myself.ownName}</h1>}
          {email !== undefined && <p className={styles.email}>Logged in as {shortEmail(email)}</p>}
          <p className={styles.soonLine}>
            Change your name <SoonLabel />
          </p>
        </header>

        <ListCard heading="Your kredse">
          {circleList.map((circle) => (
            <ListRow
              key={circle.id}
              title={names.data?.get(circle.id) ?? 'A kreds'}
              subtitle={myRole(members.byCircle.get(circle.id), myUserId)}
              trailing={<Faces members={members.byCircle.get(circle.id)} myUserId={myUserId} />}
            />
          ))}
          <ListActionRow to="/circles/new">
            <Icon name="plus" size={20} />
            Create a kreds
          </ListActionRow>
        </ListCard>

        <ListCard>
          <ListRow
            title="People"
            soon
            subtitle={others.length === 0 ? undefined : peopleLine(others.length)}
            leading={
              others.length === 0 ? undefined : (
                <AvatarCluster size="small" people={others.slice(0, MAX_FACES).map(faceOf)} />
              )
            }
          />
        </ListCard>

        <ListCard>
          <ListRow title="Settings" soon />
          <ListRow title="Help" soon />
        </ListCard>

        <Button
          variant="outlined"
          className={styles.logOut}
          onClick={() => {
            void logout();
          }}
        >
          Log out
        </Button>
      </div>
    </AppLayout>
  );
}

/** Up to 3 faces of the people in a kreds – the others, earliest first; alone, your own (UX-011, like New glimt). */
function Faces({
  members,
  myUserId,
}: {
  readonly members: ReadonlyMap<string, MemberToShow> | undefined;
  readonly myUserId: string | undefined;
}) {
  if (members === undefined) {
    return null;
  }
  const everyone = [...members.values()].sort((one, two) => one.joinedAt.localeCompare(two.joinedAt));
  const others = everyone.filter((member) => member.userId !== myUserId);
  const shown = others.length === 0 ? everyone : others;
  return <AvatarCluster size="small" people={shown.slice(0, MAX_FACES).map(faceOf)} />;
}

function faceOf(member: MemberToShow) {
  return { id: member.userId, initials: member.initials ?? '', colour: member.colour };
}

/** *You started it* or *Member* – from my role in that kreds; nothing until the list is there. */
function myRole(members: ReadonlyMap<string, MemberToShow> | undefined, myUserId: string | undefined) {
  const me = myUserId === undefined ? undefined : members?.get(myUserId);
  if (me === undefined) {
    return undefined;
  }
  return me.role === 'owner' ? 'You started it' : 'Member';
}

/** Me as my oldest kreds shows me – the same name is copied into every kreds (UX-011). */
function findMe(
  circles: readonly CircleSummary[],
  byCircle: ReadonlyMap<string, ReadonlyMap<string, MemberToShow>>,
  myUserId: string,
): MemberToShow | undefined {
  const mine = circles.map((circle) => byCircle.get(circle.id)?.get(myUserId));
  return mine.find((member) => member?.ownName != null) ?? mine.find((member) => member !== undefined);
}

/** Everyone in my kredse except me, each person once – the earliest joined first. */
function everyoneElse(
  byCircle: ReadonlyMap<string, ReadonlyMap<string, MemberToShow>>,
  myUserId: string,
): MemberToShow[] {
  const people = new Map<string, MemberToShow>();
  for (const members of byCircle.values()) {
    for (const member of members.values()) {
      if (member.userId !== myUserId && !people.has(member.userId)) {
        people.set(member.userId, member);
      }
    }
  }
  return [...people.values()].sort((one, two) => one.joinedAt.localeCompare(two.joinedAt));
}

function peopleLine(count: number): string {
  return count === 1 ? '1 person in your kredse' : `${String(count)} people in your kredse`;
}
