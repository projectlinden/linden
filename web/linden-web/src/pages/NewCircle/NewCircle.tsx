import { useState, type SyntheticEvent } from 'react';
import { useNavigate } from 'react-router';
import { useLock } from '../../lock/lock-context';
import { cleanName, MAX_NAME_LENGTH, visibleLength } from '../../sealed/clean-name';
import { AppLayout } from '../../ui/AppLayout/AppLayout';
import { Button } from '../../ui/Button/Button';
import { Chip } from '../../ui/Chip/Chip';
import { InfoBox } from '../../ui/InfoBox/InfoBox';
import { ScreenHeader } from '../../ui/ScreenHeader/ScreenHeader';
import { TextField } from '../../ui/TextField/TextField';
import styles from './NewCircle.module.css';

const NAME_IDEAS = ['Family', 'Friends', 'Neighbours'];

/** New kreds (UX-011): give it a name, then create it. Sending comes in the next step. */
export function NewCircle() {
  const navigate = useNavigate();
  const lock = useLock();
  const [name, setName] = useState('');
  const [nameError, setNameError] = useState<string | null>(null);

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
    // Sending comes in the next step.
  }

  return (
    <AppLayout>
      <ScreenHeader title="New kreds" />
      <form className={styles.form} onSubmit={create} noValidate>
        <TextField
          label="What should we call it?"
          placeholder="e.g. Family"
          value={name}
          onChange={changeName}
          length={{ used: visibleLength(name), max: MAX_NAME_LENGTH }}
          error={nameError}
          autoFocus
        />
        <div className={styles.ideas}>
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
        <InfoBox icon={lock.isReal ? 'lock' : 'info'}>
          Only the people in this kreds see its name. You can invite people afterwards.
        </InfoBox>
        <div className={styles.actions}>
          <Button type="submit">Create kreds</Button>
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
