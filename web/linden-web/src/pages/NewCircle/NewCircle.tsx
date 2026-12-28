import { type SyntheticEvent, useState } from 'react';
import { useNavigate } from 'react-router';
import { useLock } from '../../lock/lock-context';
import { cleanName, MAX_NAME_LENGTH, visibleLength } from '../../sealed/clean-name';
import { AppLayout } from '../../ui/AppLayout/AppLayout';
import { Button } from '../../ui/Button/Button';
import { Chip } from '../../ui/Chip/Chip';
import { FailureLine } from '../../ui/FailureLine/FailureLine';
import { InfoBox } from '../../ui/InfoBox/InfoBox';
import { ScreenHeader } from '../../ui/ScreenHeader/ScreenHeader';
import { TextField } from '../../ui/TextField/TextField';
import { failureMessageFor } from '../../api/failure-message';
import { isCircleIdTaken, useCreateCircle } from '../../features/circles/hooks/useCreateCircle';
import { useMyCircles } from '../../features/circles/hooks/useMyCircles';
import styles from './NewCircle.module.css';

const NAME_IDEAS = ['Family', 'Friends', 'Neighbours'];

/** New kreds (UX-011): give it a name, then create it – locked on this phone before it is sent. */
export function NewCircle() {
  const navigate = useNavigate();
  const lock = useLock();
  const [name, setName] = useState('');
  const [nameError, setNameError] = useState<string | null>(null);
  // SEC-024: one id for the whole visit of this screen – kept across Try again, new only after a taken id.
  const [circleId, setCircleId] = useState(() => crypto.randomUUID());
  const createCircle = useCreateCircle();
  // Your name comes once – after the first kreds. Not known yet counts as first: asking once too often is harmless.
  const isFirstCircle = (useMyCircles().data?.length ?? 0) === 0;

  function changeName(typed: string) {
    if (visibleLength(typed) > MAX_NAME_LENGTH) {
      return; // the field stops at 40 – the counter shows why
    }
    setName(typed);
    setNameError(null);
  }

  function create(event: SyntheticEvent) {
    event.preventDefault();
    if (cleanName(name) === null) {
      setNameError('Give your kreds a name first.');
      return;
    }
    send(circleId, { isSecondTry: false });
  }

  function send(id: string, { isSecondTry }: { isSecondTry: boolean }) {
    createCircle.mutate(
      { circleId: id, name },
      {
        onSuccess: (circle) => {
          void navigate(isFirstCircle ? `/circles/${circle.id}/my-name` : '/stuen');
        },
        onError: (error) => {
          if (isCircleIdTaken(error) && !isSecondTry) {
            const freshId = crypto.randomUUID();
            setCircleId(freshId);
            send(freshId, { isSecondTry: true });
          }
        },
      },
    );
  }

  const failure = createCircle.error === null ? null : failureMessageFor(createCircle.error);

  return (
    <AppLayout>
      <ScreenHeader title="New kreds" variant="quiet" />
      <form className={styles.form} onSubmit={create} noValidate>
        <TextField
          label="What should we call it?"
          placeholder="e.g. Family"
          value={name}
          onChange={changeName}
          length={{ used: visibleLength(name), max: MAX_NAME_LENGTH }}
          error={nameError}
          autoFocus
          labelStyle="question"
        />
        <div className={styles.ideas} role="group" aria-labelledby="name-ideas">
          <p id="name-ideas" className={styles.ideasLabel}>
            Ideas
          </p>
          <div className={styles.chips}>
            {NAME_IDEAS.map((idea) => (
              <Chip
                key={idea}
                label={idea}
                onSelect={() => {
                  changeName(idea);
                }}
              />
            ))}
          </div>
        </div>
        <InfoBox icon={lock.isReal ? 'lock' : 'info'}>
          Only the people in this kreds see its name. You can invite people afterwards.
        </InfoBox>
        <div className={styles.actions}>
          <Button type="submit" disabled={createCircle.isPending}>
            {createCircle.isPending ? 'Creating…' : 'Create kreds'}
          </Button>
          <FailureLine
            text={failure === null || createCircle.isPending ? null : failure.text}
            reference={failure?.reference}
          />
          <Button
            variant="quiet"
            onClick={() => {
              void navigate('/stuen');
            }}
          >
            Cancel
          </Button>
        </div>
      </form>
    </AppLayout>
  );
}
