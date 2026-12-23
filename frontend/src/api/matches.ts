import { getJson } from './http';

/** The JSON of the match service. Keep it equal to MatchResponse and LiveLeagueResponse there. */

export type Sport = 'FOOTBALL' | 'BASKETBALL';

/** UNKNOWN means that the match should have started or ended long ago, but no update arrived. */
export type MatchStatus =
  | 'SCHEDULED'
  | 'LIVE'
  | 'HALFTIME'
  | 'FINISHED'
  | 'POSTPONED'
  | 'CANCELLED'
  | 'UNKNOWN';

export interface League {
  id: string;
  name: string;
  country: string;
}

export interface Team {
  id: string;
  name: string;
}

export interface Match {
  id: string;
  sport: Sport;
  league: League;
  /** ISO 8601 in UTC, for example "2026-12-21T19:00:00Z". */
  kickoff: string;
  home: Team;
  away: Team;
  /** Both scores are set or both are null. Null means "no score yet", not 0. */
  homeScore: number | null;
  awayScore: number | null;
  status: MatchStatus;
  clock: string | null;
}

export interface LeagueMatches {
  league: League;
  matches: Match[];
}

export interface DayQuery {
  /** Day as YYYY-MM-DD. Today in the browser's time zone if missing. */
  date?: string;
  /** All sports if missing. */
  sport?: Sport;
}

/** Matches of one day in the browser's time zone, sorted by kickoff. */
export function fetchDayMatches(query: DayQuery, signal?: AbortSignal): Promise<Match[]> {
  const tz = Intl.DateTimeFormat().resolvedOptions().timeZone;
  return getJson('/api/matches', { ...query, tz }, signal);
}

/** Matches in play, grouped by league. */
export function fetchLiveMatches(sport?: Sport, signal?: AbortSignal): Promise<LeagueMatches[]> {
  return getJson('/api/matches/live', { sport }, signal);
}
