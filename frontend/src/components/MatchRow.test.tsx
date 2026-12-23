import { render, screen } from '@testing-library/react';
import { expect, test } from 'vitest';
import type { Match } from '../api/matches';
import { testMatch } from '../testMatch';
import { testPrediction } from '../testPrediction';
import { finishedWinner, MatchRow } from './MatchRow';

function rowText(overrides: Partial<Match>): (string | null)[] {
  render(<MatchRow match={testMatch(overrides)} />);
  return [...screen.getByRole('listitem').children].map((cell) => cell.textContent);
}

test('shows the kickoff in local time when there is no score', () => {
  // 19:00 UTC is 20:00 in Belgrade, the time zone of the tests.
  expect(rowText({})).toEqual(['Arsenal', '20:00', 'Chelsea', '']);
});

test('shows the favorite of an upcoming match at the end of the row', () => {
  const prediction = testPrediction({ probabilities: { homeWin: 0.2, draw: 0.22, awayWin: 0.58 } });
  render(<MatchRow match={testMatch()} prediction={prediction} />);
  expect(screen.getByRole('listitem').lastElementChild?.textContent).toBe('CHE 58%');
});

test('shows no favorite once the match has started', () => {
  const match = testMatch({ status: 'LIVE', homeScore: 0, awayScore: 0 });
  render(<MatchRow match={match} prediction={testPrediction()} />);
  expect(screen.queryByText(/%/)).toBeNull();
});

test('shows the score and the clock of a live match', () => {
  expect(rowText({ status: 'LIVE', homeScore: 2, awayScore: 1, clock: "67'" })).toEqual([
    'Arsenal',
    '2 - 1',
    'Chelsea',
    "67'",
  ]);
});

test('shows 0 - 0 as a score, not as a missing one', () => {
  expect(rowText({ status: 'LIVE', homeScore: 0, awayScore: 0 })).toEqual([
    'Arsenal',
    '0 - 0',
    'Chelsea',
    'Live',
  ]);
});

test('shows an unknown status as a question mark and keeps the last score', () => {
  expect(rowText({ status: 'UNKNOWN', homeScore: 1, awayScore: 0 })).toEqual([
    'Arsenal',
    '1 - 0',
    'Chelsea',
    '?',
  ]);
});

test('shows an unknown status with the kickoff when there never was a score', () => {
  expect(rowText({ status: 'UNKNOWN' })).toEqual(['Arsenal', '20:00', 'Chelsea', '?']);
});

test.each([
  ['HALFTIME', 'HT'],
  ['FINISHED', 'FT'],
  ['POSTPONED', 'Postponed'],
  ['CANCELLED', 'Cancelled'],
] as const)('shows the status %s as %s', (status, text) => {
  expect(rowText({ status })[3]).toBe(text);
});

test.each([
  [{ status: 'FINISHED', homeScore: 2, awayScore: 1 }, 'home'],
  [{ status: 'FINISHED', homeScore: 0, awayScore: 3 }, 'away'],
  [{ status: 'FINISHED', homeScore: 1, awayScore: 1 }, undefined],
  [{ status: 'LIVE', homeScore: 2, awayScore: 1 }, undefined],
  [{ status: 'FINISHED' }, undefined],
] as const)('names the winner of %o as %s', (overrides, winner) => {
  expect(finishedWinner(testMatch(overrides))).toBe(winner);
});
