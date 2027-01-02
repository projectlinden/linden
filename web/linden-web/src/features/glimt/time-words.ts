const MINUTE = 60_000;
const HOUR = 60 * MINUTE;

const WEEKDAY = new Intl.DateTimeFormat('en-GB', { weekday: 'long' });
const DAY_AND_MONTH = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short' });
const DAY_MONTH_AND_YEAR = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });

/**
 * When a glimt was shared, in the short words beside the author's name (UX-011): *Just now · 5 min · 2 h* while it is
 * still today, then *Yesterday*, a weekday up to 6 days back (*Monday*), then *12 Nov* – and *12 Nov 2025* for an
 * earlier year. Today and yesterday are the phone's calendar days, like the day labels in Stuen (UX-024).
 *
 * `now` comes from the caller, so every card on the screen uses the same moment. A time after `now` – the phone's
 * clock is behind the server's – reads *Just now*, never a negative time.
 */
export function timeWords(createdAt: Date, now: Date): string {
  const ago = now.getTime() - createdAt.getTime();
  if (ago < MINUTE) {
    return 'Just now';
  }

  const daysBack = calendarDaysBetween(createdAt, now);
  if (daysBack === 0) {
    return ago < HOUR ? `${String(Math.floor(ago / MINUTE))} min` : `${String(Math.floor(ago / HOUR))} h`;
  }
  if (daysBack === 1) {
    // Just after midnight, a glimt from a few minutes ago is still in minutes – "Yesterday" would sound far away.
    return ago < HOUR ? `${String(Math.floor(ago / MINUTE))} min` : 'Yesterday';
  }
  if (daysBack <= 6) {
    return WEEKDAY.format(createdAt);
  }
  return createdAt.getFullYear() === now.getFullYear()
    ? DAY_AND_MONTH.format(createdAt)
    : DAY_MONTH_AND_YEAR.format(createdAt);
}

/** How many midnights lie between the two moments on the phone's own calendar (a summer-time day still counts as 1). */
function calendarDaysBetween(earlier: Date, later: Date): number {
  const startOfEarlier = new Date(earlier.getFullYear(), earlier.getMonth(), earlier.getDate());
  const startOfLater = new Date(later.getFullYear(), later.getMonth(), later.getDate());
  return Math.round((startOfLater.getTime() - startOfEarlier.getTime()) / (24 * HOUR));
}
