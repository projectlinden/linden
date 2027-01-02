import { useEffect, useState } from 'react';

/** The current moment, renewed every minute – so *Just now* turns into *1 min* without a reload, on every card at once. */
export function useNow(): Date {
  const [now, setNow] = useState(() => new Date());
  useEffect(() => {
    const timer = window.setInterval(() => {
      setNow(new Date());
    }, 60_000);
    return () => {
      window.clearInterval(timer);
    };
  }, []);
  return now;
}
