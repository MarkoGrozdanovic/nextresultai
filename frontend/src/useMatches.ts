import { useEffect, useState } from 'react';
import type { LiveMatchUpdate, PredictionEvent } from './api/live';
import { fetchDayMatches, fetchLiveMatches, type Sport } from './api/matches';
import { patchMatches, reactionTo, type MatchData } from './liveUpdates';
import { useLiveUpdates, type Connection } from './useLiveUpdates';

/** How long to wait between two loads while there is no live connection. */
export const REFRESH_INTERVAL_MS = 30_000;

interface State {
  sport: Sport | undefined;
  /** The last data that was loaded, with the live updates since. It is kept when a load fails. */
  data?: MatchData;
  failed: boolean;
  /** Counts the finished loads, failed ones too. The fallback polling waits after each one. */
  answers: number;
}

interface Result {
  data?: MatchData;
  failed: boolean;
  /** The state of the live gateway connection. Unless it is connected, the matches are polled. */
  connection: Connection;
  /** Counts the finished loads. It grows after every connect, start and end of a match, and poll. */
  loads: number;
}

/**
 * Loads the live matches and today's matches, and keeps them current with the live updates. It
 * loads them again after every connect, because the gateway has no replay, and polls them while the
 * gateway is not connected. Live predictions arrive on the same connection and are passed on.
 */
export function useMatches(
  sport: Sport | undefined,
  onPrediction: (event: PredictionEvent) => void,
): Result {
  const [state, setState] = useState<State>({ sport, failed: false, answers: 0 });
  // Changing this number loads both lists again.
  const [reloads, setReloads] = useState(0);
  const reload = () => setReloads((count) => count + 1);

  const handleUpdate = (update: LiveMatchUpdate) => {
    switch (reactionTo(update)) {
      case 'patch':
        setState((previous) => {
          const data = previous.data && patchMatches(previous.data, update);
          return data === previous.data ? previous : { ...previous, data };
        });
        break;
      case 'reload':
        reload();
        break;
      case 'ignore':
        break;
    }
  };
  const connection = useLiveUpdates(reload, handleUpdate, onPrediction);

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;

    async function load() {
      try {
        const [live, today] = await Promise.all([
          fetchLiveMatches(sport, signal),
          fetchDayMatches({ sport }, signal),
        ]);
        if (!signal.aborted) {
          setState((previous) => ({
            sport,
            data: { live, today },
            failed: false,
            answers: previous.answers + 1,
          }));
        }
      } catch (error) {
        if (!signal.aborted) {
          console.error('Could not load the matches', error);
          setState((previous) => ({
            sport,
            data: previous.sport === sport ? previous.data : undefined,
            failed: true,
            answers: previous.answers + 1,
          }));
        }
      }
    }

    void load();
    // A newer load replaces this one, so an old answer never overwrites a newer one.
    return () => controller.abort();
  }, [sport, reloads]);

  const connected = connection === 'connected';
  useEffect(() => {
    if (connected) {
      return;
    }
    // Wait after the answer, so that slow requests never overlap.
    const timer = window.setTimeout(() => setReloads((count) => count + 1), REFRESH_INTERVAL_MS);
    return () => window.clearTimeout(timer);
  }, [connected, state.answers]);

  // Right after a filter change, the state still belongs to the previous sport.
  return state.sport === sport
    ? { data: state.data, failed: state.failed, connection, loads: state.answers }
    : { failed: false, connection, loads: state.answers };
}
