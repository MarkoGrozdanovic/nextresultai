import { useEffect, useState } from 'react';
import {
  fetchDayMatches,
  fetchLiveMatches,
  type LeagueMatches,
  type Match,
  type Sport,
} from './api/matches';

export const REFRESH_INTERVAL_MS = 30_000;

interface MatchData {
  live: LeagueMatches[];
  today: Match[];
}

interface State {
  sport: Sport | undefined;
  /** The last data that was loaded. It is kept when a later refresh fails. */
  data?: MatchData;
  failed: boolean;
}

/** Loads the live matches and today's matches, and refreshes them regularly. */
export function useMatches(sport: Sport | undefined): { data?: MatchData; failed: boolean } {
  const [state, setState] = useState<State>({ sport, failed: false });

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    let timer: number | undefined;

    async function refresh() {
      try {
        const [live, today] = await Promise.all([
          fetchLiveMatches(sport, signal),
          fetchDayMatches({ sport }, signal),
        ]);
        if (!signal.aborted) {
          setState({ sport, data: { live, today }, failed: false });
        }
      } catch (error) {
        if (!signal.aborted) {
          console.error('Could not load the matches', error);
          setState((previous) => ({
            sport,
            data: previous.sport === sport ? previous.data : undefined,
            failed: true,
          }));
        }
      }
      // Wait after the answer, so that slow requests never overlap.
      if (!signal.aborted) {
        timer = window.setTimeout(refresh, REFRESH_INTERVAL_MS);
      }
    }

    void refresh();
    return () => {
      controller.abort();
      window.clearTimeout(timer);
    };
  }, [sport]);

  // Right after a filter change, the state still belongs to the previous sport.
  return state.sport === sport ? state : { failed: false };
}
