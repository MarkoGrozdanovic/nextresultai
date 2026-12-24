import type { LiveMatchUpdate } from './api/live';
import type { LeagueMatches, Match } from './api/matches';

export interface MatchData {
  live: LeagueMatches[];
  /** The matches of the selected day, sorted by kickoff. */
  day: Match[];
}

/**
 * What the page does with an update. A start or an end changes which matches are live, and the
 * match service knows the grouping, so both lists are loaded again. Other changes are patched in.
 * Scheduled, rescheduled and cancelled matches are ignored: the update has no kickoff time, and the
 * fixture sync sends many of them at once.
 */
export function reactionTo(update: LiveMatchUpdate): 'patch' | 'reload' | 'ignore' {
  switch (update.type) {
    case 'SCORE_CHANGED':
    case 'CLOCK_UPDATED':
    case 'STATUS_CHANGED':
      return 'patch';
    case 'MATCH_STARTED':
    case 'MATCH_FINISHED':
      return 'reload';
    case 'MATCH_SCHEDULED':
    case 'MATCH_RESCHEDULED':
    case 'MATCH_CANCELLED':
      return 'ignore';
  }
}

/**
 * Puts the score, status and clock of the update into the match with the same id, in both lists.
 * Returns the same object if no list has the match, so React does not render again.
 */
export function patchMatches(data: MatchData, update: LiveMatchUpdate): MatchData {
  let found = false;
  const patch = (match: Match): Match => {
    if (match.id !== update.matchId) {
      return match;
    }
    found = true;
    return {
      ...match,
      homeScore: update.homeScore,
      awayScore: update.awayScore,
      status: update.status,
      clock: update.clock,
    };
  };
  const live = data.live.map((league) => ({ ...league, matches: league.matches.map(patch) }));
  const day = data.day.map(patch);
  return found ? { live, day } : data;
}
