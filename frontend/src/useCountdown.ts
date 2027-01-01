import { useEffect, useState } from 'react';

/** Counts seconds down to 0. Returns the seconds left and a function that starts it. */
export function useCountdown(): [number, (seconds: number) => void] {
  const [secondsLeft, setSecondsLeft] = useState(0);
  const [endsAt, setEndsAt] = useState<number>();

  useEffect(() => {
    if (endsAt === undefined) {
      return;
    }
    // Compared with the clock, because browsers slow down the timers of a tab in the background.
    const timer = window.setInterval(() => {
      const left = Math.max(0, Math.ceil((endsAt - Date.now()) / 1000));
      setSecondsLeft(left);
      if (left === 0) {
        setEndsAt(undefined);
      }
    }, 1000);
    return () => window.clearInterval(timer);
  }, [endsAt]);

  const start = (seconds: number) => {
    setSecondsLeft(seconds);
    setEndsAt(Date.now() + seconds * 1000);
  };
  return [secondsLeft, start];
}
