import type { LeagueMatches, Match } from './api/matches';

/**
 * Groups the matches by league. The order is kept: matches that are sorted by kickoff stay sorted
 * inside their league, and the league with the earliest match comes first.
 */
export function groupByLeague(matches: Match[]): LeagueMatches[] {
  const groups = new Map<string, LeagueMatches>();
  for (const match of matches) {
    const group = groups.get(match.league.id);
    if (group) {
      group.matches.push(match);
    } else {
      groups.set(match.league.id, { league: match.league, matches: [match] });
    }
  }
  return [...groups.values()];
}
