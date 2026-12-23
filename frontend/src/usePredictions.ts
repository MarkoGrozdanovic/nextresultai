import { useCallback, useRef, useState } from 'react';
import type { PredictionEvent } from './api/live';
import { fetchPredictions, MAX_MATCH_IDS, type Prediction } from './api/predictions';
import { fromEvent, mergePredictions, type Predictions } from './predictions';

/** Rows that come on the screen within this time are loaded with one request. */
export const COLLECT_MS = 100;

interface Result {
  predictions: Predictions;
  /** Applies a pushed event. */
  receive: (event: PredictionEvent) => void;
  /** Loads the predictions of the live matches again, and those still missing on the screen. */
  refresh: (liveMatchIds: string[]) => void;
  /** Loads the prediction of an upcoming match that came on the screen, unless it is known. */
  watch: (matchId: string) => () => void;
}

/**
 * Keeps the latest prediction of each match. Predictions are an extra: a failed load is only
 * logged, and the page works without them. All returned functions stay the same between renders.
 */
export function usePredictions(): Result {
  const [predictions, setPredictions] = useState<Predictions>(new Map());
  // The same map, readable outside of rendering.
  const known = useRef(predictions);
  const onScreen = useRef(new Set<string>());
  const timer = useRef<number>(undefined);

  const merge = useCallback((incoming: Prediction[]) => {
    known.current = mergePredictions(known.current, incoming);
    setPredictions(known.current);
  }, []);

  const load = useCallback(
    async (matchIds: string[]) => {
      if (matchIds.length === 0) {
        return;
      }
      try {
        merge(await fetchPredictions(matchIds));
      } catch (error) {
        console.error('Could not load the predictions', error);
      }
    },
    [merge],
  );

  const refresh = useCallback(
    (liveMatchIds: string[]) => {
      const missing = [...onScreen.current].filter((id) => !known.current.has(id));
      const matchIds = [...new Set([...liveMatchIds, ...missing])];
      for (let i = 0; i < matchIds.length; i += MAX_MATCH_IDS) {
        void load(matchIds.slice(i, i + MAX_MATCH_IDS));
      }
    },
    [load],
  );

  const receive = useCallback((event: PredictionEvent) => merge([fromEvent(event)]), [merge]);

  const watch = useCallback(
    (matchId: string) => {
      onScreen.current.add(matchId);
      // One timer for all rows, started by the first one.
      timer.current ??= window.setTimeout(() => {
        timer.current = undefined;
        refresh([]);
      }, COLLECT_MS);
      return () => void onScreen.current.delete(matchId);
    },
    [refresh],
  );

  return { predictions, receive, refresh, watch };
}
