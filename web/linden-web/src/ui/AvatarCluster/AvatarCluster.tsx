import { Avatar, type PersonColour } from '../Avatar/Avatar';
import styles from './AvatarCluster.module.css';

export interface ClusterPerson {
  readonly initials: string;
  readonly colour: PersonColour;
}

interface AvatarClusterProps {
  readonly people: readonly ClusterPerson[];
}

/**
 * A small group of overlapping avatars – "people live here" (UX-016). Decoration only: hidden from screen readers.
 * The size from the `size-cluster-*` tokens; the ring between them in `--cluster-ring-colour` (default `bg`), so it
 * blends with whatever background the cluster sits on.
 */
export function AvatarCluster({ people }: AvatarClusterProps) {
  return (
    <div className={styles.cluster} aria-hidden="true">
      {people.map((person) => (
        <span key={`${person.initials}-${person.colour}`} className={styles.person}>
          <Avatar initials={person.initials} colour={person.colour} />
        </span>
      ))}
    </div>
  );
}
