import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { App } from './App';
import { testMatch } from './testMatch';
import { REFRESH_INTERVAL_MS } from './useMatches';

const fetchMock = vi.fn<(url: string) => Promise<Response>>();

beforeEach(() => {
  vi.useFakeTimers();
  vi.stubGlobal('fetch', fetchMock);
  vi.spyOn(console, 'error').mockImplementation(() => undefined);
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  fetchMock.mockReset();
});

function serverHasOneLiveMatch() {
  const match = testMatch({ status: 'LIVE', homeScore: 2, awayScore: 1, clock: "67'" });
  fetchMock.mockImplementation(async (url) =>
    Response.json(
      url.startsWith('/api/matches/live') ? [{ league: match.league, matches: [match] }] : [match],
    ),
  );
}

function serverIsDown() {
  fetchMock.mockImplementation(async () => new Response(null, { status: 500 }));
}

async function passTime(ms: number) {
  await act(() => vi.advanceTimersByTimeAsync(ms));
}

test('shows a loading message, then the live matches and the matches of today', async () => {
  serverHasOneLiveMatch();
  render(<App />);
  expect(screen.getByRole('status').textContent).toBe('Loading matches…');

  await passTime(0);

  expect(screen.queryByRole('status')).toBeNull();
  expect(screen.getAllByText('2 - 1')).toHaveLength(2);
  expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([
    '/api/matches/live',
    '/api/matches?tz=Europe%2FBelgrade',
  ]);
});

test('loads the matches of the selected sport', async () => {
  serverHasOneLiveMatch();
  render(<App />);
  await passTime(0);
  fetchMock.mockClear();

  fireEvent.click(screen.getByRole('button', { name: 'Basketball' }));
  expect(screen.getByRole('status')).toBeDefined();
  await passTime(0);

  expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([
    '/api/matches/live?sport=BASKETBALL',
    '/api/matches?sport=BASKETBALL&tz=Europe%2FBelgrade',
  ]);
});

test('shows an error and recovers with the next refresh', async () => {
  serverIsDown();
  render(<App />);
  await passTime(0);
  expect(screen.getByRole('alert').textContent).toContain('Could not load');

  serverHasOneLiveMatch();
  await passTime(REFRESH_INTERVAL_MS);

  expect(screen.queryByRole('alert')).toBeNull();
  expect(screen.getAllByText('2 - 1')).toHaveLength(2);
});

test('keeps the old matches when a refresh fails', async () => {
  serverHasOneLiveMatch();
  render(<App />);
  await passTime(0);

  serverIsDown();
  await passTime(REFRESH_INTERVAL_MS);

  expect(screen.getByRole('alert').textContent).toContain('older data');
  expect(screen.getAllByText('2 - 1')).toHaveLength(2);
});
