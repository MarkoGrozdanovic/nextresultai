import { expect, test } from 'vitest';
import type { MatchStatus } from './api/matches';
import { windowOf } from './matchWindow';
import { testMatch } from './testMatch';

const size = { before: 2, after: 2 };

function cut(...statuses: MatchStatus[]) {
  const matches = statuses.map((status, i) => testMatch({ id: String(i), status }));
  const { earlier, shown, later } = windowOf(matches, size);
  return [earlier, shown, later].map((part) => part.map(({ id }) => id).join(''));
}

test('shows the last results and the next matches', () => {
  expect(
    cut('FINISHED', 'FINISHED', 'FINISHED', 'SCHEDULED', 'SCHEDULED', 'SCHEDULED'),
  ).toEqual(['0', '1234', '5']);
});

test('fills the window with results when nothing is left to play', () => {
  expect(cut('FINISHED', 'FINISHED', 'FINISHED', 'FINISHED', 'FINISHED')).toEqual(['0', '1234', '']);
});

test('hides nothing when there are few matches', () => {
  expect(cut('FINISHED', 'SCHEDULED')).toEqual(['', '01', '']);
  expect(cut()).toEqual(['', '', '']);
});
