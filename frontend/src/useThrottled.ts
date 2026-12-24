import { useCallback, useEffect, useRef } from 'react';

/**
 * Limits how often the action runs. The first call runs it at once. Calls within the interval after a
 * run are collected into one run at its end, so the last call is never lost. The returned function
 * stays the same between renders if the action does.
 */
export function useThrottled(action: () => void, intervalMs: number): () => void {
  // Set while the interval after a run is not over.
  const timer = useRef<number>(undefined);
  const calledAgain = useRef(false);

  useEffect(
    () => () => {
      window.clearTimeout(timer.current);
      timer.current = undefined;
      calledAgain.current = false;
    },
    [],
  );

  return useCallback(() => {
    function run() {
      calledAgain.current = false;
      timer.current = window.setTimeout(() => {
        timer.current = undefined;
        if (calledAgain.current) {
          run();
        }
      }, intervalMs);
      action();
    }

    if (timer.current === undefined) {
      run();
    } else {
      calledAgain.current = true;
    }
  }, [action, intervalMs]);
}
