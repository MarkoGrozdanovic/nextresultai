import { useState } from 'react';
import type { Match, Sport } from './api/matches';
import { countSports, type SportCounts } from './sportCounts';

/**
 * Remembers the match counts of the sport filter. A filtered answer has only one sport, so the counts
 * of the other options stay from the last answer that had them.
 */
export function useSportCounts(sport: Sport | undefined, today: Match[] | undefined): SportCounts {
  const [state, setState] = useState<{ today?: Match[]; counts: SportCounts }>({ counts: {} });
  if (today && today !== state.today) {
    const next = { today, counts: { ...state.counts, ...countSports(sport, today) } };
    setState(next);
    return next.counts;
  }
  return state.counts;
}
