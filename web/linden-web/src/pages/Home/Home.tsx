import { useAuth } from '../../auth/auth-context';
import { failureMessageFor } from '../../api/failure-message';
import { useCircleNames } from '../../features/circles/hooks/useCircleNames';
import { useMyCircles } from '../../features/circles/hooks/useMyCircles';
import { AppIcon } from '../../ui/AppIcon/AppIcon';
import { Button, ButtonLink } from '../../ui/Button/Button';
import { EmptyState } from '../../ui/EmptyState/EmptyState';
import { QuietMode } from '../../ui/QuietMode/QuietMode';
import { ScreenHeader } from '../../ui/ScreenHeader/ScreenHeader';
import { YouLink } from '../../ui/YouLink/YouLink';
import { Feed } from './Feed';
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
      <HomeContent />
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

/** One of: a failure line, the empty state, or – with circles – the glimt. */
function HomeContent() {
  const circles = useMyCircles();
  const circleNames = useCircleNames(circles.data);

  if (circles.isSuccess && circles.data.length === 0) {
    return (
      <EmptyState
        title="It's quiet here"
        text="Create your first kreds – your family, a few good friends – and their glimt will show up here."
        action={<ButtonLink to="/circles/new">Create your first kreds</ButtonLink>}
      />
    );
  }
  if (circles.isSuccess && circleNames.data !== undefined) {
    return <Feed circles={circles.data} circleNames={circleNames.data} />;
  }
  const problem = circles.error ?? circles.failureReason;
  if (problem !== null) {
    return <p className={styles.problem}>{failureMessageFor(problem).text}</p>;
  }
  return null; // the first answer usually comes within a moment – nothing flashes
}
