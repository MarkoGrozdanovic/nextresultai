import { fireEvent, render, screen } from '@testing-library/react';
import { expect, test, vi } from 'vitest';
import type { Match } from '../api/matches';
import type { Prediction } from '../api/predictions';
import { finishedWinner } from '../status';
import { testMatch } from '../testMatch';
import { testPrediction } from '../testPrediction';
import { MatchRow } from './MatchRow';

function renderRow(overrides: Partial<Match>, prediction?: Prediction) {
  const onSelect = vi.fn();
  render(<MatchRow match={testMatch(overrides)} prediction={prediction} onSelect={onSelect} />);
  const row = screen.getByRole('button');
  return {
    row,
    onSelect,
    time: row.querySelector('.match-time')?.textContent,
    teams: [...row.querySelectorAll('.team')].map(
      (team) => (team.querySelector('.team-name')?.textContent ?? '') + '|' +
        (team.lastElementChild?.className === 'team-name' ? '' : team.lastElementChild?.textContent),
    ),
    line: [...row.querySelectorAll<HTMLElement>('.segment')].map(({ style }) => style.flexGrow),
  };
}

test('shows the kickoff in local time when there is no score', () => {
  // 19:00 UTC is 20:00 in Belgrade, the time zone of the tests.
  const { time, teams, line } = renderRow({});
  expect(time).toBe('20:00');
  expect(teams).toEqual(['Arsenal|', 'Chelsea|']);
  expect(line).toEqual([]);
});

test('an upcoming match shows the chance next to its favorite', () => {
  const prediction = testPrediction({ probabilities: { homeWin: 0.2, draw: 0.22, awayWin: 0.58 } });
  const { teams, line } = renderRow({}, prediction);
  expect(teams).toEqual(['Arsenal|', 'Chelsea|favorite 58%']);
  expect(line).toEqual(['20', '22', '58']);
});

test('a live match shows scores, the clock and the line, but no favorite', () => {
  const live = { status: 'LIVE', homeScore: 0, awayScore: 0, clock: "67'" } as const;
  const { time, teams, line } = renderRow(live, testPrediction());
  expect(time).toBe("Live 67'");
  expect(teams).toEqual(['Arsenal|0', 'Chelsea|0']);
  expect(line).toEqual(['50', '30', '20']);
});

test('the line has no part for a draw in basketball', () => {
  const live = { status: 'LIVE', homeScore: 50, awayScore: 40, sport: 'BASKETBALL' } as const;
  const prediction = testPrediction({ probabilities: { homeWin: 0.655, draw: 0, awayWin: 0.345 } });
  expect(renderRow(live, prediction).line).toEqual(['66', '34']);
});

test('a finished match has no line, because its result is certain', () => {
  const finished = { status: 'FINISHED', homeScore: 2, awayScore: 1 } as const;
  const { time, line } = renderRow(finished, testPrediction());
  expect(time).toBe('20:00 FT');
  expect(line).toEqual([]);
});

test.each([
  ['POSTPONED', '20:00 Postponed'],
  ['CANCELLED', '20:00 Cancelled'],
  ['UNKNOWN', '20:00 No update'],
  ['HALFTIME', 'Live HT'],
] as const)('shows the status %s as %s', (status, text) => {
  expect(renderRow({ status }).time).toBe(text);
});

test('opens the details with a click', () => {
  const { row, onSelect } = renderRow({});
  fireEvent.click(row);
  expect(onSelect).toHaveBeenCalledWith('sim:1');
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
