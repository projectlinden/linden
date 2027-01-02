import { type SyntheticEvent, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { failureMessageFor } from '../../api/failure-message';
import { useCircleNames } from '../../features/circles/hooks/useCircleNames';
import { useMyCircles } from '../../features/circles/hooks/useMyCircles';
import { keepDraft, takeDraft } from '../../features/glimt/draft';
import { fitsInOneGlimt } from '../../features/glimt/glimt-content';
import { isPostIdTaken, useCreateGlimt } from '../../features/glimt/hooks/useCreateGlimt';
import { useMe } from '../../features/account/hooks/useMe';
import { useCircleMembers } from '../../features/people/hooks/useCircleMembers';
import { firstGraphemes, visibleLength } from '../../sealed/clean-name';
import { cleanText } from '../../sealed/clean-text';
import { AppLayout } from '../../ui/AppLayout/AppLayout';
import { AvatarCluster } from '../../ui/AvatarCluster/AvatarCluster';
import { Button, ButtonLink } from '../../ui/Button/Button';
import { ChoiceChips } from '../../ui/ChoiceChips/ChoiceChips';
import { EmptyState } from '../../ui/EmptyState/EmptyState';
import { FailureLine } from '../../ui/FailureLine/FailureLine';
import { InfoBox } from '../../ui/InfoBox/InfoBox';
import { ScreenHeader } from '../../ui/ScreenHeader/ScreenHeader';
import { TextField } from '../../ui/TextField/TextField';
import styles from './NewGlimt.module.css';

/** The longest glimt text, in characters as a person sees them (UX-011, decided 2027-01-02). */
const MAX_GLIMT_LENGTH = 2000;

/** At most this many other people's faces in the box – the rest as +N (UX chat, 2027-01-02). */
const MAX_FACES = 3;

/**
 * New glimt (UX-011, DESIGN.md – text only until photos come): choose the kreds, write, share. Sealed on this phone for
 * the chosen kreds before it is sent. Opened from the bar's *glimt +*; `?circle=<id>` chooses the kreds Stuen shows.
 */
export function NewGlimt() {
  const circles = useMyCircles();

  if (circles.isSuccess && circles.data.length === 0) {
    return (
      <AppLayout>
        <ScreenHeader title="New glimt" variant="quiet" />
        <EmptyState
          title="No kreds yet"
          text="A glimt is shared with a kreds. Create your first one – your family, a few good friends."
          action={<ButtonLink to="/circles/new">Create your first kreds</ButtonLink>}
          wayOut={<CancelToStuen />}
        />
      </AppLayout>
    );
  }
  if (!circles.isSuccess) {
    const problem = circles.error ?? circles.failureReason;
    return (
      <AppLayout>
        <ScreenHeader title="New glimt" variant="quiet" />
        {problem !== null && <p className={styles.problem}>{failureMessageFor(problem).text}</p>}
      </AppLayout>
    );
  }
  return <GlimtForm circleIds={circles.data.map((circle) => circle.id)} />;
}

function GlimtForm({ circleIds }: { readonly circleIds: readonly string[] }) {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const circleNames = useCircleNames(useMyCircles().data);
  const createGlimt = useCreateGlimt();

  // A kept draft comes back once; otherwise the kreds Stuen showed, or the first one.
  const [kept] = useState(() => takeDraft());
  const wanted = kept?.circleId ?? searchParams.get('circle');
  const [circleId, setCircleId] = useState(() =>
    wanted !== null && circleIds.includes(wanted) ? wanted : (circleIds[0] ?? ''),
  );
  const [text, setText] = useState(kept?.text ?? '');
  const [textError, setTextError] = useState<string | null>(null);
  const [textNote, setTextNote] = useState<string | null>(null);
  const [askingAboutDraft, setAskingAboutDraft] = useState(false);
  // SEC-024: one id for the whole visit of this screen – kept across Try again, new only after a taken id.
  const [postId, setPostId] = useState(() => crypto.randomUUID());
  const members = useCircleMembers(circleId);
  const me = useMe();

  const circleName = circleNames.data?.get(circleId) ?? null;
  const others = (members.data ?? [])
    .filter((member) => member.userId !== me.data?.userId)
    .sort((one, two) => one.joinedAt.localeCompare(two.joinedAt));
  const myself = (members.data ?? []).find((member) => member.userId === me.data?.userId);
  // Who will read it (UX chat, 2027-01-02): up to 3 others, the earliest first, then +N; alone – only my own face.
  const shownFaces = others.length === 0 ? (myself === undefined ? [] : [myself]) : others.slice(0, MAX_FACES);
  const faces = shownFaces.map((member) => ({
    id: member.userId,
    initials: member.initials ?? '',
    colour: member.colour,
  }));
  const moreThanShown = Math.max(0, others.length - MAX_FACES);

  function changeText(typed: string) {
    // The field stops at 2,000 characters (UX-011, 2027-01-02). A longer paste keeps its first 2,000 – never silently:
    // the line stays until the next typing or paste.
    const tooLong = visibleLength(typed) > MAX_GLIMT_LENGTH;
    setText(tooLong ? firstGraphemes(typed, MAX_GLIMT_LENGTH) : typed);
    setTextNote(tooLong ? 'Only the first 2,000 characters were kept.' : null);
    setTextError(null);
  }

  function share(event: SyntheticEvent) {
    event.preventDefault();
    if (cleanText(text) === null) {
      setTextError('Write something or add a photo.');
      return;
    }
    if (!fitsInOneGlimt(text)) {
      setTextError('This glimt is too long – make it a little shorter.'); // checked here, before anything is sent
      return;
    }
    send(postId, { isSecondTry: false });
  }

  function send(id: string, { isSecondTry }: { isSecondTry: boolean }) {
    createGlimt.mutate(
      { postId: id, circleId, text },
      {
        onSuccess: () => {
          void navigate('/stuen');
        },
        onError: (error) => {
          if (isPostIdTaken(error) && !isSecondTry) {
            const freshId = crypto.randomUUID();
            setPostId(freshId);
            send(freshId, { isSecondTry: true });
          }
        },
      },
    );
  }

  function cancel() {
    if (cleanText(text) === null) {
      void navigate('/stuen');
      return;
    }
    setAskingAboutDraft(true); // only New glimt asks (DESIGN.md § 4) – a longer text is at stake
  }

  const failure = createGlimt.error === null ? null : failureMessageFor(createGlimt.error);

  return (
    <AppLayout>
      <ScreenHeader title="New glimt" variant="quiet" />
      <form className={styles.form} onSubmit={share} noValidate>
        {circleIds.length > 1 && (
          <ChoiceChips
            legend="Share with"
            choices={circleIds.map((id) => ({ value: id, label: circleNames.data?.get(id) ?? 'A kreds' }))}
            selected={circleId}
            onSelect={setCircleId}
          />
        )}
        <TextField
          label="Your glimt"
          labelNote="Danish for a glimpse"
          placeholder="What's happening, in a few words?"
          value={text}
          onChange={changeText}
          length={{ used: visibleLength(text), max: MAX_GLIMT_LENGTH, showFromLeft: 50 }}
          error={textError}
          note={textNote}
          autoFocus
          multiline
        />
        <InfoBox
          icon="people"
          leading={faces.length > 0 ? <AvatarCluster people={faces} size="small" more={moreThanShown} /> : undefined}
        >
          <WhoSeesIt circleName={circleName} alone={members.isSuccess && others.length === 0} />
        </InfoBox>
        {askingAboutDraft ? (
          <div className={styles.actions} role="group" aria-labelledby="keep-draft">
            <p id="keep-draft" className={styles.question}>
              Keep your draft?
            </p>
            <p className={styles.questionText}>You&apos;ve started writing. Keep it for later?</p>
            <Button
              onClick={() => {
                keepDraft(circleId, text);
                void navigate('/stuen');
              }}
            >
              Keep it
            </Button>
            <Button
              variant="quiet"
              onClick={() => {
                void navigate('/stuen');
              }}
            >
              Throw it away
            </Button>
          </div>
        ) : (
          <div className={styles.actions}>
            <Button type="submit" disabled={createGlimt.isPending}>
              {createGlimt.isPending ? 'Sharing…' : circleName === null ? 'Share' : `Share with ${circleName}`}
            </Button>
            <FailureLine
              text={failure === null || createGlimt.isPending ? null : failure.text}
              reference={failure?.reference}
            />
            <Button variant="quiet" onClick={cancel}>
              Cancel
            </Button>
          </div>
        )}
      </form>
    </AppLayout>
  );
}

/**
 * The box's sentence – the only part a screen reader reads; the faces are decoration. Alone in the kreds it says so,
 * so nobody thinks a glimt reaches people who aren't there yet.
 */
function WhoSeesIt({ circleName, alone }: { readonly circleName: string | null; readonly alone: boolean }) {
  if (circleName === null) {
    return alone ? 'Only you are in this kreds so far.' : 'Only this kreds can see this glimt.';
  }
  return alone ? (
    <>
      Only you are in <strong>{circleName}</strong> so far.
    </>
  ) : (
    <>
      Only <strong>{circleName}</strong> can see this glimt.
    </>
  );
}

/** The way out when there is nothing to do here yet – under the main button, never top left (DESIGN.md § 0). */
function CancelToStuen() {
  const navigate = useNavigate();
  return (
    <Button
      variant="quiet"
      onClick={() => {
        void navigate('/stuen');
      }}
    >
      Cancel
    </Button>
  );
}
