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
import { isSameCircleName } from '../../features/circles/circle-name';
import { useCircleNames } from '../../features/circles/hooks/useCircleNames';
import { isCircleIdTaken, useCreateCircle } from '../../features/circles/hooks/useCreateCircle';
import { useMyCircles } from '../../features/circles/hooks/useMyCircles';
import { useMe } from '../../features/account/hooks/useMe';
import { useCopyMyNameToCircle } from '../../features/people/hooks/useCopyMyNameToCircle';
import styles from './NewCircle.module.css';

const NAME_IDEAS = ['Family', 'Friends', 'Neighbours', 'Board games'];

/** New kreds (UX-011): give it a name, then create it – locked on this phone before it is sent. */
export function NewCircle() {
  const navigate = useNavigate();
  const lock = useLock();
  const [name, setName] = useState('');
  const [nameError, setNameError] = useState<string | null>(null);
  // SEC-024: one id for the whole visit of this screen – kept across Try again, new only after a taken id.
  const [circleId, setCircleId] = useState(() => crypto.randomUUID());
  const createCircle = useCreateCircle();
  const copyMyName = useCopyMyNameToCircle();
  const me = useMe();
  // Your name comes once – after the first kreds. Not known yet counts as first: asking once too often is harmless.
  const earlierCircles = useMyCircles().data ?? [];
  const earlierNames = useCircleNames(earlierCircles).data;
  const isFirstCircle = earlierCircles.length === 0;
  const isWorking = createCircle.isPending || copyMyName.isPending;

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
    // Only among the names this phone can open – one that can't be shown can't be compared (UX-008 item 5).
    const taken = [...(earlierNames?.values() ?? [])].find(
      (earlier): earlier is string => earlier !== null && isSameCircleName(earlier, name),
    );
    if (taken !== undefined) {
      setNameError(`You already have a kreds called ${taken}.`);
      return;
    }
    send(circleId, { isSecondTry: false });
  }

  function send(id: string, { isSecondTry }: { isSecondTry: boolean }) {
    createCircle.mutate(
      { circleId: id, name },
      {
        onSuccess: (circle) => {
          if (isFirstCircle || me.data === undefined) {
            void navigate(`/circles/${circle.id}/my-name`);
            return;
          }
          // A later kreds: my name travels along by itself. No name to copy, or the copy failed → ask for it once.
          copyMyName.mutate(
            {
              newCircleId: circle.id,
              earlierCircles: earlierCircles.filter((earlier) => earlier.id !== circle.id),
              myUserId: me.data.userId,
            },
            {
              onSuccess: (copied) => {
                void navigate(copied ? '/stuen' : `/circles/${circle.id}/my-name`);
              },
              onError: () => {
                void navigate(`/circles/${circle.id}/my-name`);
              },
            },
          );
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
          <Button type="submit" disabled={isWorking}>
            {isWorking ? 'Creating…' : 'Create kreds'}
          </Button>
          <FailureLine text={failure === null || isWorking ? null : failure.text} reference={failure?.reference} />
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
