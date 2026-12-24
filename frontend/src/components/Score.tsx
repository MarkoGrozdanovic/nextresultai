import { useState } from 'react';

/**
 * The score of one team. It turns blue for a moment when it changes. The first score does not: going
 * from "no score yet" to 0 is the kickoff, not a goal.
 */
export function Score({ value }: { value: number }) {
  const changes = useChangeCount(value);
  // A new key mounts a new element, which starts the CSS animation again on every change.
  return (
    <span key={changes} className={changes > 0 ? 'score flash' : 'score'}>
      {value}
    </span>
  );
}

/** How often the value changed since the first render. */
function useChangeCount(value: number): number {
  const [state, setState] = useState({ value, changes: 0 });
  if (state.value !== value) {
    // Updating state while rendering is React's way to react to a changed prop without an effect.
    const next = { value, changes: state.changes + 1 };
    setState(next);
    return next.changes;
  }
  return state.changes;
}
