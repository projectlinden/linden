import { describe, expect, it } from 'vitest';
import { timeWords } from '@/features/glimt/time-words';

// Promise (UX-011): every glimt says when it was shared, in short words, by one rule on every phone. The edges –
// midnight, a week back, a new year – are wrong quietly and nobody notices on one screen (test rule 2).
// Times are built from local parts, so the tests mean the same in every time zone.
const at = (month: number, day: number, hour: number, minute = 0, year = 2027) =>
  new Date(year, month - 1, day, hour, minute);

describe('timeWords', () => {
  it('shows Just now, then minutes, then hours on the same day', () => {
    const now = at(3, 10, 15, 0);
    expect(timeWords(new Date(2027, 2, 10, 14, 59, 30), now)).toBe('Just now'); // 30 seconds ago
    expect(timeWords(at(3, 10, 14, 55), now)).toBe('5 min');
    expect(timeWords(at(3, 10, 13, 0), now)).toBe('2 h');
    expect(timeWords(at(3, 10, 0, 5), now)).toBe('14 h');
  });

  it('says Yesterday just after midnight for a glimt from before midnight', () => {
    expect(timeWords(at(3, 9, 23, 0), at(3, 10, 0, 30))).toBe('Yesterday');
    // …but a few minutes ago stays in minutes
    expect(timeWords(at(3, 9, 23, 50), at(3, 10, 0, 10))).toBe('20 min');
  });

  it('shows the date, not the weekday, from 7 days back', () => {
    const now = at(3, 10, 12); // a Wednesday
    expect(timeWords(at(3, 4, 12), now)).toBe('Thursday'); // 6 days back
    expect(timeWords(at(3, 3, 12), now)).toBe('3 Mar'); // 7 days back – "Wednesday" would look like today's week
  });

  it('adds the year for a glimt from an earlier year', () => {
    expect(timeWords(at(11, 12, 9, 0, 2026), at(1, 20, 9))).toBe('12 Nov 2026');
  });

  it("says Just now when the phone's clock is behind the server's", () => {
    expect(timeWords(at(3, 10, 15, 3), at(3, 10, 15, 0))).toBe('Just now');
  });
});
