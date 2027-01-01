import styles from './Avatar.module.css';

/**
 * The 8 person colours (UX-014). Their order and names are fixed: the automatic colour is picked by position, and
 * the names are the colour ids in a person's sealed profile – never reorder or rename them.
 */
export type PersonColour = 'moss' | 'fjord' | 'birch' | 'heather' | 'lingonberry' | 'cloudberry' | 'sea' | 'granite';

interface AvatarProps {
  /** One or two capital letters, already worked out from the person's name. */
  readonly initials: string;
  readonly colour: PersonColour;
}

/**
 * A person as their initials on their own soft colour, on a horizon, inside a ring (UX-014, design system v1 → Avatar,
 * changed 2027-01-01). Its size comes from `--avatar-size` (default `--size-avatar`, 40 px); under 36 px the caller
 * sets `--avatar-ring-width: 0px`, from 56 px `2.5px`. Hidden from screen readers – it always stands next to the
 * person's name, or is only decoration.
 */
export function Avatar({ initials, colour }: AvatarProps) {
  return (
    <span className={[styles.avatar, styles[colour]].filter(Boolean).join(' ')} aria-hidden="true">
      {initials}
    </span>
  );
}
