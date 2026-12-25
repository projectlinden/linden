import { useAuth } from '../../auth/auth-context';
import { ApiError } from '../../api/api-error';
import { failureMessage } from '../../api/failure-message';
import { useMyCircles } from '../../features/circles/hooks/useMyCircles';
import { AppIcon } from '../../ui/AppIcon/AppIcon';
import { Button, ButtonLink } from '../../ui/Button/Button';
import { EmptyState } from '../../ui/EmptyState/EmptyState';
import { QuietMode } from '../../ui/QuietMode/QuietMode';
import { ScreenHeader } from '../../ui/ScreenHeader/ScreenHeader';
import { YouLink } from '../../ui/YouLink/YouLink';
import styles from './Home.module.css';

/** Stuen – home after logging in: the header, and what is true right now about your circles. */
export function Home() {
  const { logout } = useAuth();

  return (
    <>
      <ScreenHeader
        title="Stuen"
        leading={<AppIcon size={36} decorative />}
        actions={
          <>
            {/* The "soon" sheet that explains hygge comes in a later step. */}
            <QuietMode onClick={() => undefined} />
            <YouLink to="/you" />
          </>
        }
      />
      <StuenContent />
      {/* Temporary – Log out moves to You (web item 9b). */}
      <Button
        variant="quiet"
        className={styles.logOut}
        onClick={() => {
          void logout();
        }}
      >
        Log out
      </Button>
    </>
  );
}

/** One of: a failure line, the empty state, or – with circles – a calm line until the posts come. */
function StuenContent() {
  const circles = useMyCircles();

  if (circles.isSuccess && circles.data.length === 0) {
    return (
      <EmptyState
        title="It's quiet here"
        text="Create your first kreds – your family, a few good friends – and their glimt will show up here."
        action={<ButtonLink to="/circles/new">Create your first kreds</ButtonLink>}
      />
    );
  }
  if (circles.isSuccess) {
    // Working text until the posts exist – not designed yet.
    return <EmptyState title="It's quiet here" text="Glimt from your kredse will show up here." />;
  }
  const problem = circles.error ?? circles.failureReason;
  if (problem !== null) {
    return <p className={styles.problem}>{messageFor(problem)}</p>;
  }
  return null; // the first answer usually comes within a moment – nothing flashes
}

function messageFor(error: Error): string {
  return error instanceof ApiError
    ? failureMessage(error.failure).text
    : 'Something went wrong on our side. Try again in a moment.';
}
