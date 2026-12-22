import { expect, test } from 'vitest';
import type { LiveMatchUpdate, MatchEventType } from './api/live';
import { patchMatches, reactionTo, type MatchData } from './liveUpdates';
import { testMatch } from './testMatch';

function update(overrides: Partial<LiveMatchUpdate> = {}): LiveMatchUpdate {
  return {
    matchId: 'sim:1',
    type: 'SCORE_CHANGED',
    sport: 'FOOTBALL',
    league: 'Premier League',
    homeTeam: 'Arsenal',
    awayTeam: 'Chelsea',
    homeScore: 1,
    awayScore: 0,
    status: 'HALFTIME',
    clock: null,
    occurredAt: '2026-12-21T19:47:00Z',
    ...overrides,
  };
}

const live = testMatch({ status: 'LIVE', homeScore: 0, awayScore: 0, clock: "44'" });
const other = testMatch({ id: 'sim:2' });
const data: MatchData = { live: [{ league: live.league, matches: [live] }], today: [live, other] };

test('patches score, status and clock of the match in both lists', () => {
  const patched = patchMatches(data, update());

  const expected = { ...live, homeScore: 1, awayScore: 0, status: 'HALFTIME', clock: null };
  expect(patched.live[0]?.matches).toEqual([expected]);
  expect(patched.today).toEqual([expected, other]);
});

test('returns the same data for a match that is on no list', () => {
  expect(patchMatches(data, update({ matchId: 'sim:999' }))).toBe(data);
});

test.each<[MatchEventType, string]>([
  ['SCORE_CHANGED', 'patch'],
  ['CLOCK_UPDATED', 'patch'],
  ['STATUS_CHANGED', 'patch'],
  ['MATCH_STARTED', 'reload'],
  ['MATCH_FINISHED', 'reload'],
  ['MATCH_SCHEDULED', 'ignore'],
  ['MATCH_RESCHEDULED', 'ignore'],
  ['MATCH_CANCELLED', 'ignore'],
])('reacts to %s with %s', (type, reaction) => {
  expect(reactionTo(update({ type }))).toBe(reaction);
});
