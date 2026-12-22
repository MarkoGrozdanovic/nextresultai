import { expect, test } from 'vitest';
import { countSports } from './sportCounts';
import { testMatch } from './testMatch';

const today = [
  testMatch({ id: 'sim:1' }),
  testMatch({ id: 'sim:2', sport: 'BASKETBALL' }),
  testMatch({ id: 'sim:3' }),
];

test('counts every sport when there is no filter', () => {
  expect(countSports(undefined, today)).toEqual({ ALL: 3, FOOTBALL: 2, BASKETBALL: 1 });
});

test('counts only the selected sport, because the other sports were not loaded', () => {
  expect(countSports('BASKETBALL', today.slice(1, 2))).toEqual({ BASKETBALL: 1 });
});

test('counts zero matches', () => {
  expect(countSports(undefined, [])).toEqual({ ALL: 0, FOOTBALL: 0, BASKETBALL: 0 });
});
