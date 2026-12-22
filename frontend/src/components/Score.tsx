import { useState } from 'react';

interface Props {
  home: number;
  away: number;
  className?: string;
}

/**
 * A score that flashes once when it changes. The first score of a match does not flash: going from
 * "no score yet" to 0 - 0 is the kickoff, not a goal.
 */
export function Score({ home, away, className = 'score-value' }: Props) {
  const text = `${home} - ${away}`;
  const changes = useChangeCount(text);
  // A new key mounts a new element, which starts the CSS animation again on every change.
  return (
    <span key={changes} className={changes > 0 ? `${className} flash` : className}>
      {text}
    </span>
  );
}

/** How often the value changed since the first render. */
function useChangeCount(value: string): number {
  const [state, setState] = useState({ value, changes: 0 });
  if (state.value !== value) {
    // Updating state while rendering is React's way to react to a changed prop without an effect.
    const next = { value, changes: state.changes + 1 };
    setState(next);
    return next.changes;
  }
  return state.changes;
}
