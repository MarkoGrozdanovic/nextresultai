import { useCallback, useEffect, useState } from 'react';
import type { LiveMatchUpdate, LiveSession, PredictionEvent } from './api/live';
import { fetchDayMatches, fetchLiveMatches } from './api/matches';
import { dateParam, type Day } from './day';
import { patchMatches, reactionTo, type MatchData } from './liveUpdates';
import { useLiveUpdates, type Connection } from './useLiveUpdates';
import { useThrottled } from './useThrottled';

/** How long to wait between two loads while there is no live connection. */
export const REFRESH_INTERVAL_MS = 30_000;

/** Starts and ends of matches load the lists at most once in this time. A catch-up sends hundreds. */
export const RELOAD_INTERVAL_MS = 2_000;

interface State {
  /** The day that the data belongs to. */
  day: Day;
  /** The last data that was loaded, with the live updates since. It is kept when a load fails. */
  data?: MatchData;
  failed: boolean;
  /** Counts the finished loads, failed ones too. The fallback polling waits after each one. */
  answers: number;
}

interface Result {
  /** Undefined until the selected day is loaded. */
  data?: MatchData;
  /** The data of the last loaded day. The sidebar keeps it while another day is loading. */
  lastData?: MatchData;
  failed: boolean;
  /** The state of the live gateway connection. Unless it is connected, the matches are polled. */
  connection: Connection;
  /** The connection itself, for the comments. */
  session: LiveSession | undefined;
  /** Counts the finished loads. It grows after every connect, starts and ends of matches, and poll. */
  loads: number;
}

/**
 * Loads the live matches and the matches of one day, and keeps them current with the live updates. It
 * loads them again after every connect, because the gateway has no replay, and polls them while the
 * gateway is not connected. Live predictions arrive on the same connection and are passed on.
 */
export function useMatches(
  day: Day,
  onPrediction: (event: PredictionEvent) => void,
): Result {
  const [state, setState] = useState<State>({ day, failed: false, answers: 0 });
  // Changing this number loads both lists again.
  const [reloads, setReloads] = useState(0);
  const reload = useCallback(() => setReloads((count) => count + 1), []);
  const reloadThrottled = useThrottled(reload, RELOAD_INTERVAL_MS);

  const handleUpdate = (update: LiveMatchUpdate) => {
    switch (reactionTo(update)) {
      case 'patch':
        setState((previous) => {
          const data = previous.data && patchMatches(previous.data, update);
          return data === previous.data ? previous : { ...previous, data };
        });
        break;
      case 'reload':
        reloadThrottled();
        break;
      case 'ignore':
        break;
    }
  };
  const { connection, session } = useLiveUpdates(reload, handleUpdate, onPrediction);

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;

    async function load() {
      try {
        const [live, matches] = await Promise.all([
          fetchLiveMatches(signal),
          fetchDayMatches(dateParam(day), signal),
        ]);
        if (!signal.aborted) {
          setState((previous) => ({
            day,
            data: { live, day: matches },
            failed: false,
            answers: previous.answers + 1,
          }));
        }
      } catch (error) {
        if (!signal.aborted) {
          console.error('Could not load the matches', error);
          setState((previous) => ({
            day,
            data: previous.day === day ? previous.data : undefined,
            failed: true,
            answers: previous.answers + 1,
          }));
        }
      }
    }

    void load();
    // A newer load replaces this one, so an old answer never overwrites a newer one.
    return () => controller.abort();
  }, [day, reloads]);

  const connected = connection === 'connected';
  useEffect(() => {
    if (connected) {
      return;
    }
    // Wait after the answer, so that slow requests never overlap.
    const timer = window.setTimeout(() => setReloads((count) => count + 1), REFRESH_INTERVAL_MS);
    return () => window.clearTimeout(timer);
  }, [connected, state.answers]);

  const { data: lastData, failed, answers: loads } = state;
  // Right after a change of the day, the state still belongs to the previous one.
  return state.day === day
    ? { data: lastData, lastData, failed, connection, session, loads }
    : { lastData, failed: false, connection, session, loads };
}
