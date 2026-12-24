import type { Match } from './api/matches';

export interface MatchWindow {
  earlier: Match[];
  shown: Match[];
  later: Match[];
}

/**
 * Cuts the matches of a league, sorted by kickoff, around the next one: the last results and the
 * next matches are shown, the rest waits behind a button. A day can have hundreds of matches. When
 * nothing is left to play, the last matches of the day fill the whole window.
 */
export function windowOf(matches: Match[], size: { before: number; after: number }): MatchWindow {
  const next = matches.findIndex(({ status }) => status === 'SCHEDULED');
  const end = next === -1 ? matches.length : Math.min(next + size.after, matches.length);
  const start = Math.max(0, next === -1 ? end - size.before - size.after : next - size.before);
  return {
    earlier: matches.slice(0, start),
    shown: matches.slice(start, end),
    later: matches.slice(end),
  };
}
