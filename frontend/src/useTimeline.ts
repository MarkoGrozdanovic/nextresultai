import { useEffect, useState } from 'react';
import { fetchTimeline, type Prediction, type TimelinePoint } from './api/predictions';

interface State {
  matchId: string;
  points?: TimelinePoint[];
  failed: boolean;
}

/**
 * The live predictions of one match. It is loaded again with every new prediction, which also closes
 * the gap after a lost connection. Points are undefined until the first answer.
 */
export function useTimeline(
  matchId: string,
  latest: Prediction | undefined,
): { points?: TimelinePoint[]; failed: boolean } {
  const [state, setState] = useState<State>({ matchId, failed: false });
  const latestAt = latest?.occurredAt;

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    fetchTimeline(matchId, signal).then(
      (points) => {
        if (!signal.aborted) {
          setState({ matchId, points, failed: false });
        }
      },
      (error: unknown) => {
        if (!signal.aborted) {
          console.error('Could not load the timeline', error);
          // Keep an older line of the same match.
          setState((previous) => ({
            matchId,
            points: previous.matchId === matchId ? previous.points : undefined,
            failed: true,
          }));
        }
      },
    );
    return () => controller.abort();
  }, [matchId, latestAt]);

  if (state.matchId !== matchId) {
    return { failed: false };
  }
  return { points: state.points && withLatest(state.points, latest), failed: state.failed };
}

/**
 * Adds the latest prediction if the timeline does not have it yet. It is published just before the
 * prediction service commits it, so an answer can be one step behind the push.
 */
export function withLatest(
  points: TimelinePoint[],
  latest: Prediction | undefined,
): TimelinePoint[] {
  if (!latest?.occurredAt) {
    return points;
  }
  const last = points.at(-1);
  if (last && Date.parse(last.occurredAt) >= Date.parse(latest.occurredAt)) {
    return points;
  }
  const { occurredAt, probabilities, expectedScore, mostLikelyScore } = latest;
  return [...points, { occurredAt, probabilities, expectedScore, mostLikelyScore }];
}
