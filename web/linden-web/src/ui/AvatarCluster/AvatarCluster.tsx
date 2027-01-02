import { Avatar, type PersonColour } from '../Avatar/Avatar';
import styles from './AvatarCluster.module.css';

export interface ClusterPerson {
  /** Keeps two people with the same letters and colour apart. */
  readonly id?: string;
  /** Empty when the person has no name to show – the avatar is then the neutral shape. */
  readonly initials: string;
  readonly colour: PersonColour;
}

interface AvatarClusterProps {
  readonly people: readonly ClusterPerson[];
  /** `small` – the 28px faces, horizon only, no ring (UX-014): inside a box or on pages where you type. */
  readonly size?: 'normal' | 'small';
  /** How many more people there are than faces shown – a small grey circle *+N* at the end. */
  readonly more?: number;
}

/**
 * A small group of overlapping avatars – "people live here" (UX-016). Decoration only: hidden from screen readers.
 * The size from the `size-cluster-*` tokens; the ring between them in `--cluster-ring-colour` (default `bg`), so it
 * blends with whatever background the cluster sits on.
 */
export function AvatarCluster({ people, size = 'normal', more = 0 }: AvatarClusterProps) {
  return (
    <div className={size === 'small' ? [styles.cluster, styles.small].join(' ') : styles.cluster} aria-hidden="true">
      {people.map((person, index) => (
        <span key={person.id ?? `${String(index)}-${person.initials}-${person.colour}`} className={styles.person}>
          <Avatar initials={person.initials} colour={person.colour} />
        </span>
      ))}
      {more > 0 && (
        <span className={styles.person}>
          <span className={styles.more}>+{more}</span>
        </span>
      )}
    </div>
  );
}
