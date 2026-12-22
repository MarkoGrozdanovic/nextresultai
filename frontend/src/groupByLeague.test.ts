import { expect, test } from 'vitest';
import { groupByLeague } from './groupByLeague';
import { testMatch } from './testMatch';

const premierLeague = { id: 'sim:39', name: 'Premier League', country: 'England' };
const nba = { id: 'sim:12', name: 'NBA', country: 'USA' };

test('groups matches by league and keeps their order', () => {
  const groups = groupByLeague([
    testMatch({ id: 'sim:1', league: nba }),
    testMatch({ id: 'sim:2', league: premierLeague }),
    // Parsed JSON has a new league object for every match, so only the id may count.
    testMatch({ id: 'sim:3', league: { ...nba } }),
  ]);

  expect(groups.map(({ league, matches }) => [league.name, matches.map((m) => m.id)])).toEqual([
    ['NBA', ['sim:1', 'sim:3']],
    ['Premier League', ['sim:2']],
  ]);
});

test('keeps leagues with the same name apart', () => {
  const groups = groupByLeague([
    testMatch({ id: 'sim:1', league: premierLeague }),
    testMatch({ id: 'sim:2', league: { ...premierLeague, id: 'sim:333', country: 'Ukraine' } }),
  ]);

  expect(groups).toHaveLength(2);
});

test('returns no groups for no matches', () => {
  expect(groupByLeague([])).toEqual([]);
});
