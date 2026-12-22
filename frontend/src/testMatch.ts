import type { Match } from './api/matches';

/** A scheduled football match for tests. */
export function testMatch(overrides: Partial<Match> = {}): Match {
  return {
    id: 'sim:1',
    sport: 'FOOTBALL',
    league: { id: 'sim:39', name: 'Premier League', country: 'England' },
    kickoff: '2026-12-21T19:00:00Z',
    home: { id: 'sim:42', name: 'Arsenal' },
    away: { id: 'sim:49', name: 'Chelsea' },
    homeScore: null,
    awayScore: null,
    status: 'SCHEDULED',
    clock: null,
    ...overrides,
  };
}
