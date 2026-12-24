import { expect, test } from 'vitest';
import { listing, liveMatches, matchesOf } from './listing';
import { testMatch } from './testMatch';

const premierLeague = { id: 'sim:39', name: 'Premier League', country: 'England' };
const ukraine = { id: 'sim:333', name: 'Premier League', country: 'Ukraine' };
const nba = { id: 'sim:12', name: 'NBA', country: 'USA' };

test('pins live matches and groups the others by league id, sorted like the sidebar', () => {
  const { pinned, leagues } = listing(
    [
      testMatch({ id: '1', league: nba }),
      testMatch({ id: '2', league: ukraine }),
      testMatch({ id: '3', league: premierLeague }),
      testMatch({ id: '4', league: { ...nba } }),
      testMatch({ id: '5', league: nba, status: 'HALFTIME' }),
    ],
    { kind: 'all' },
    '',
  );

  expect(pinned.map(({ id }) => id)).toEqual(['5']);
  expect(leagues.map(({ league, matches }) => [league.country, matches.map((m) => m.id)])).toEqual([
    ['England', ['3']],
    ['Ukraine', ['2']],
    ['USA', ['1', '4']],
  ]);
});

test('every word of the search must be found, in any field', () => {
  const madrid = testMatch({
    home: { id: 'rma', name: 'Real Madrid' },
    league: { id: 'sim:140', name: 'La Liga', country: 'Spain' },
  });
  const found = (query: string) => listing([madrid], { kind: 'all' }, query).leagues.length === 1;

  expect(found('real liga')).toBe(true);
  expect(found(' SPAIN ')).toBe(true);
  expect(found('real nba')).toBe(false);
});

test('today has a live match from before midnight, and each match only once', () => {
  const late = testMatch({ id: 'late', status: 'LIVE' });
  const live = testMatch({ id: 'live', status: 'LIVE' });
  const next = testMatch({ id: 'next' });
  const data = { live: [{ league: live.league, matches: [late, live] }], day: [live, next] };

  expect(liveMatches(data)).toEqual([late, live]);
  expect(matchesOf(data, 'today')).toEqual([late, live, next]);
  expect(matchesOf(data, 'yesterday')).toEqual([live, next]);
});
