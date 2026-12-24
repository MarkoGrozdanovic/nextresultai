import type { Match } from './api/matches';

/** The clock of a match in play, or its status in one short word. Empty before the kickoff. */
export function clockText({ status, clock }: Match): string {
  switch (status) {
    case 'SCHEDULED':
      return '';
    case 'LIVE':
      return clock ?? 'Live';
    case 'HALFTIME':
      return 'HT';
    case 'FINISHED':
      return 'FT';
    case 'POSTPONED':
      return 'Postponed';
    case 'CANCELLED':
      return 'Cancelled';
    case 'UNKNOWN':
      return 'No update';
  }
}

/** The status as a full sentence or word, for the detail panel. */
export function statusText(match: Match): string {
  switch (match.status) {
    case 'SCHEDULED':
      return 'Not started';
    case 'HALFTIME':
      return 'Halftime';
    case 'FINISHED':
      return 'Full time';
    case 'UNKNOWN':
      return 'Outdated: no update arrived for a long time';
    default:
      return clockText(match);
  }
}

/** The side that won a finished match, or undefined for a draw and for every other status. */
export function finishedWinner(match: Match): 'home' | 'away' | undefined {
  if (match.status !== 'FINISHED' || match.homeScore === null || match.awayScore === null) {
    return undefined;
  }
  if (match.homeScore === match.awayScore) {
    return undefined;
  }
  return match.homeScore > match.awayScore ? 'home' : 'away';
}
