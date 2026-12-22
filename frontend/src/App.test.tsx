import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { LiveMatchUpdate } from './api/live';
import { App } from './App';
import { testMatch } from './testMatch';
import { Client, connectStomp, disconnectStomp, sendStomp } from './testStompClient';
import { REFRESH_INTERVAL_MS } from './useMatches';

vi.mock('@stomp/stompjs', () => import('./testStompClient'));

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
  Client.instances = [];
});

function serverHasOneLiveMatch() {
  const match = testMatch({ status: 'LIVE', homeScore: 2, awayScore: 1, clock: "67'" });
  fetchMock.mockImplementation(async (url) =>
    Response.json(
      url.startsWith('/api/matches/live') ? [{ league: match.league, matches: [match] }] : [match],
    ),
  );
}

function liveUpdate(overrides: Partial<LiveMatchUpdate>): LiveMatchUpdate {
  return {
    matchId: 'sim:1',
    type: 'SCORE_CHANGED',
    sport: 'FOOTBALL',
    league: 'Premier League',
    homeTeam: 'Arsenal',
    awayTeam: 'Chelsea',
    homeScore: 2,
    awayScore: 1,
    status: 'LIVE',
    clock: "67'",
    occurredAt: '2026-12-21T20:07:00Z',
    ...overrides,
  };
}

function push(update: LiveMatchUpdate) {
  sendStomp('/topic/matches/live', JSON.stringify(update));
}

/** Renders the page, connects the live gateway and waits for both loads. */
async function renderConnected() {
  render(<App />);
  await passTime(0);
  connectStomp();
  await passTime(0);
  fetchMock.mockClear();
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

test('patches a new score into both lists, and it flashes', async () => {
  serverHasOneLiveMatch();
  await renderConnected();

  push(liveUpdate({ homeScore: 3, awayScore: 1, clock: "71'" }));

  const scores = screen.getAllByText('3 - 1');
  expect(scores).toHaveLength(2);
  for (const score of scores) {
    expect(score.className).toContain('flash');
  }
  expect(screen.getAllByText("71'")).toHaveLength(2);
  expect(fetchMock).not.toHaveBeenCalled();
});

test('ignores an update of a match that is not on the page', async () => {
  serverHasOneLiveMatch();
  await renderConnected();

  push(liveUpdate({ matchId: 'sim:999', homeScore: 5, awayScore: 5 }));

  expect(screen.queryByText('5 - 5')).toBeNull();
  expect(screen.getAllByText('2 - 1')).toHaveLength(2);
});

test('loads both lists again when a match starts', async () => {
  serverHasOneLiveMatch();
  await renderConnected();

  push(liveUpdate({ matchId: 'sim:2', type: 'MATCH_STARTED', homeScore: 0, awayScore: 0 }));
  await passTime(0);

  expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([
    '/api/matches/live',
    '/api/matches?tz=Europe%2FBelgrade',
  ]);
});

test('says connecting until the first connect, even if the first attempt fails', async () => {
  serverHasOneLiveMatch();
  render(<App />);
  await passTime(0);
  expect(screen.getByText('Connecting…')).toBeDefined();

  disconnectStomp();
  expect(screen.getByText('Connecting…')).toBeDefined();
  expect(screen.queryByText('Reconnecting…')).toBeNull();

  connectStomp();
  expect(screen.getByText('Connected')).toBeDefined();
});

test('shows the connection state and loads both lists again after a reconnect', async () => {
  serverHasOneLiveMatch();
  await renderConnected();
  expect(screen.getByText('Connected')).toBeDefined();

  disconnectStomp();
  expect(screen.getByText('Reconnecting…')).toBeDefined();
  expect(fetchMock).not.toHaveBeenCalled();

  connectStomp();
  await passTime(0);
  expect(screen.getByText('Connected')).toBeDefined();
  expect(fetchMock).toHaveBeenCalledTimes(2);
});

test('polls only while the live gateway is not connected', async () => {
  serverHasOneLiveMatch();
  await renderConnected();

  await passTime(3 * REFRESH_INTERVAL_MS);
  expect(fetchMock).not.toHaveBeenCalled();

  disconnectStomp();
  await passTime(REFRESH_INTERVAL_MS);
  expect(fetchMock).toHaveBeenCalledTimes(2);
  await passTime(REFRESH_INTERVAL_MS);
  expect(fetchMock).toHaveBeenCalledTimes(4);
});
