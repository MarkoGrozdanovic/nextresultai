import { fireEvent, render, screen } from '@testing-library/react';
import { expect, test } from 'vitest';
import type { Match } from '../api/matches';
import { testMatch } from '../testMatch';
import { LeagueGroup } from './LeagueGroup';

// jsdom has no layout, so nothing is ever on the screen.
const noPredictions = { predictions: new Map(), onUpcomingVisible: undefined };

const league = { id: 'sim:39', name: 'Premier League', country: 'England' };

function match(id: string, home: string, status: Match['status']): Match {
  const scored = status !== 'SCHEDULED';
  return testMatch({
    id,
    league,
    home: { id: `${id}-home`, name: home },
    status,
    homeScore: scored ? 1 : null,
    awayScore: scored ? 0 : null,
  });
}

const matches = [
  match('sim:1', 'Fulham', 'FINISHED'),
  match('sim:2', 'Everton', 'FINISHED'),
  match('sim:3', 'Arsenal', 'LIVE'),
  match('sim:4', 'Brentford', 'SCHEDULED'),
];

test('hides finished matches at first and shows them on request', () => {
  render(<LeagueGroup {...noPredictions} league={league} matches={matches} />);
  expect(screen.queryByText('Fulham')).toBeNull();
  expect(screen.getByText('Arsenal')).toBeDefined();
  expect(screen.getByText('Brentford')).toBeDefined();

  fireEvent.click(screen.getByRole('button', { name: 'Show 2 finished' }));

  expect(screen.getByText('Fulham')).toBeDefined();
  expect(screen.getByText('Everton')).toBeDefined();
  expect(screen.getByRole('button', { name: 'Hide finished' }).getAttribute('aria-expanded')).toBe(
    'true',
  );
});

test('hides the finished matches again', () => {
  render(<LeagueGroup {...noPredictions} league={league} matches={matches} />);
  fireEvent.click(screen.getByRole('button', { name: 'Show 2 finished' }));
  fireEvent.click(screen.getByRole('button', { name: 'Hide finished' }));
  expect(screen.queryByText('Fulham')).toBeNull();
});

test('offers no button when no match is finished', () => {
  render(<LeagueGroup {...noPredictions} league={league} matches={matches.slice(2)} />);
  expect(screen.queryByRole('button', { name: /finished/ })).toBeNull();
});

test('collapses and opens the whole league', () => {
  render(<LeagueGroup {...noPredictions} league={league} matches={matches} />);
  const toggle = screen.getByRole('button', { name: /Premier League/ });
  expect(toggle.getAttribute('aria-expanded')).toBe('true');

  fireEvent.click(toggle);

  expect(toggle.getAttribute('aria-expanded')).toBe('false');
  expect(screen.queryByText('Arsenal')).toBeNull();
  expect(screen.queryByRole('button', { name: /finished/ })).toBeNull();

  fireEvent.click(toggle);
  expect(screen.getByText('Arsenal')).toBeDefined();
});
