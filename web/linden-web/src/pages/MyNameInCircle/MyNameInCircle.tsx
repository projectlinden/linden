import { type SyntheticEvent, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { failureMessageFor } from '../../api/failure-message';
import { initialsFrom } from '../../features/people/initials';
import { useMyAutomaticColour } from '../../features/people/hooks/useMyAutomaticColour';
import { useSaveMyProfile } from '../../features/people/hooks/useSaveMyProfile';
import { cleanName, MAX_NAME_LENGTH, visibleLength } from '../../sealed/clean-name';
import { AppLayout } from '../../ui/AppLayout/AppLayout';
import { Avatar } from '../../ui/Avatar/Avatar';
import { Button } from '../../ui/Button/Button';
import { InfoBox } from '../../ui/InfoBox/InfoBox';
import { ScreenHeader } from '../../ui/ScreenHeader/ScreenHeader';
import { TextField } from '../../ui/TextField/TextField';
import styles from './MyNameInCircle.module.css';

/** Your name (UX-011, UX-014) – once, after the first kreds: the avatar follows the typing. */
export function MyNameInCircle() {
  const navigate = useNavigate();
  const { circleId = '' } = useParams();
  const { colour, error: colourError } = useMyAutomaticColour();
  const saveProfile = useSaveMyProfile();
  const [name, setName] = useState('');
  const [nameError, setNameError] = useState<string | null>(null);

  function changeName(typed: string) {
    if (visibleLength(typed) > MAX_NAME_LENGTH) {
      return;
    }
    setName(typed);
    setNameError(null);
  }

  function save(event: SyntheticEvent) {
    event.preventDefault();
    if (cleanName(name) === null) {
      setNameError('Tell us what people should call you.');
      return;
    }
    if (colour === undefined) {
      return; // the button is disabled until the colour is there
    }
    saveProfile.mutate(
      { circleId, profile: { name, colour } },
      {
        onSuccess: () => {
          void navigate('/stuen');
        },
      },
    );
  }

  const problem = saveProfile.error ?? colourError;
  const failure = problem === null ? null : failureMessageFor(problem);

  return (
    <AppLayout>
      <ScreenHeader title="Almost there" />
      <form className={styles.form} onSubmit={save} noValidate>
        <div className={styles.avatar}>
          <Avatar initials={initialsFrom(name) ?? ''} colour={colour ?? 'granite'} />
        </div>
        <TextField
          label="And what should people call you?"
          placeholder="e.g. Erik Hansen"
          value={name}
          onChange={changeName}
          length={{ used: visibleLength(name), max: MAX_NAME_LENGTH }}
          error={nameError}
          autoFocus
        />
        <InfoBox icon="info">
          Your kredse see this name. You can change it later – tap your picture at the top right.
        </InfoBox>
        <div className={styles.actions}>
          <Button type="submit" disabled={colour === undefined || saveProfile.isPending}>
            {saveProfile.isPending ? 'Saving…' : 'Done'}
          </Button>
          <div className={styles.failure} aria-live="polite">
            {failure !== null && !saveProfile.isPending && (
              <>
                <p className={styles.failureText}>{failure.text}</p>
                {failure.reference !== undefined && <p className={styles.reference}>Reference: {failure.reference}</p>}
              </>
            )}
          </div>
        </div>
      </form>
    </AppLayout>
  );
}
