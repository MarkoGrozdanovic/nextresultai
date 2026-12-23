import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { LiveMatchUpdate, PredictionEvent } from './api/live';
import type { Match } from './api/matches';
import type { Prediction } from './api/predictions';
import { App } from './App';
import { FakeIntersectionObserver, scrollIntoView, scrollOut } from './testIntersectionObserver';
import { testMatch } from './testMatch';
import { testPrediction } from './testPrediction';
import { Client, connectStomp, disconnectStomp, sendStomp } from './testStompClient';
import { REFRESH_INTERVAL_MS } from './useMatches';
import { COLLECT_MS } from './usePredictions';

vi.mock('@stomp/stompjs', () => import('./testStompClient'));

const fetchMock = vi.fn<(url: string) => Promise<Response>>();

beforeEach(() => {
  vi.useFakeTimers();
  vi.stubGlobal('fetch', fetchMock);
  vi.stubGlobal('IntersectionObserver', FakeIntersectionObserver);
  vi.spyOn(console, 'error').mockImplementation(() => undefined);
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  fetchMock.mockReset();
  Client.instances = [];
  FakeIntersectionObserver.instances = [];
});

const liveMatch = testMatch({ status: 'LIVE', homeScore: 2, awayScore: 1, clock: "67'" });

function serverHasOneLiveMatch() {
  serverHas([liveMatch], []);
}

/** The answers of the match service and of the prediction service, null if that one is down. */
function serverHas(today: Match[], predictions: Prediction[] | null) {
  const live = today.filter((match) => match.status === 'LIVE');
  fetchMock.mockImplementation(async (url) => {
    if (url.startsWith('/api/predictions')) {
      const ids = new URL(url, location.href).searchParams.get('matchIds')?.split(',');
      return predictions
        ? Response.json(predictions.filter(({ matchId }) => ids?.includes(matchId)))
        : new Response(null, { status: 503 });
    }
    return Response.json(
      url.startsWith('/api/matches/live')
        ? live.map((match) => ({ league: match.league, matches: [match] }))
        : today,
    );
  });
}

function requests(path: '/api/matches' | '/api/predictions'): string[] {
  return fetchMock.mock.calls
    .map(([url]) => decodeURIComponent(url))
    .filter((url) => url.startsWith(path));
}

function predictionEvent(overrides: Partial<PredictionEvent>): PredictionEvent {
  return {
    version: 1,
    matchId: 'sim:1',
    occurredAt: '2026-12-21T20:07:00Z',
    trigger: 'SCORE_CHANGED',
    homeWin: 0.9,
    draw: 0.08,
    awayWin: 0.02,
    expectedHomeScore: 3.2,
    expectedAwayScore: 1.1,
    likelyHomeScore: 3,
    likelyAwayScore: 1,
    ...overrides,
  };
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
  expect(requests('/api/matches')).toEqual([
    '/api/matches/live',
    '/api/matches?tz=Europe/Belgrade',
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

  expect(requests('/api/matches')).toEqual([
    '/api/matches/live?sport=BASKETBALL',
    '/api/matches?sport=BASKETBALL&tz=Europe/Belgrade',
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

  expect(requests('/api/matches')).toEqual([
    '/api/matches/live',
    '/api/matches?tz=Europe/Belgrade',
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
  expect(requests('/api/matches')).toHaveLength(2);
});

test('polls only while the live gateway is not connected', async () => {
  serverHasOneLiveMatch();
  await renderConnected();

  await passTime(3 * REFRESH_INTERVAL_MS);
  expect(fetchMock).not.toHaveBeenCalled();

  disconnectStomp();
  await passTime(REFRESH_INTERVAL_MS);
  expect(requests('/api/matches')).toHaveLength(2);
  await passTime(REFRESH_INTERVAL_MS);
  expect(requests('/api/matches')).toHaveLength(4);
});

test('shows a skeleton until the prediction is loaded, then the win probability', async () => {
  serverHas([liveMatch], [testPrediction()]);
  render(<App />);
  await passTime(0);

  expect(requests('/api/predictions')).toEqual(['/api/predictions?matchIds=sim:1']);
  expect(screen.getByText('Win probability')).toBeDefined();
  expect(screen.getByText('50%')).toBeDefined();
});

test('keeps the skeleton and shows no error when the predictions cannot be loaded', async () => {
  serverHas([liveMatch], null);
  const { container } = render(<App />);
  await passTime(0);

  expect(container.querySelector('.skeleton-bar.probability')).not.toBeNull();
  expect(screen.queryByRole('alert')).toBeNull();
  expect(screen.getAllByText('2 - 1')).toHaveLength(2);
});

test('patches a pushed prediction into the card without a request', async () => {
  serverHas([liveMatch], [testPrediction()]);
  await renderConnected();

  sendStomp('/topic/predictions/live', JSON.stringify(predictionEvent({})));

  expect(screen.getByText('90%')).toBeDefined();
  expect(screen.getByText('3–1')).toBeDefined();
  expect(fetchMock).not.toHaveBeenCalled();
});

test('loads the predictions of the live matches again after a reconnect', async () => {
  serverHas([liveMatch, testMatch({ id: 'sim:2' })], [testPrediction()]);
  await renderConnected();

  disconnectStomp();
  expect(requests('/api/predictions')).toEqual([]);
  connectStomp();
  await passTime(0);

  expect(requests('/api/predictions')).toEqual(['/api/predictions?matchIds=sim:1']);
});

test('loads the favorites with one request, only for the upcoming matches on the screen', async () => {
  const upcoming = ['sim:2', 'sim:3', 'sim:4'].map((id) => testMatch({ id }));
  serverHas([liveMatch, ...upcoming], upcoming.map(({ id }) => testPrediction({ matchId: id })));
  await renderConnected();
  const [first, second, third] = screen.getAllByRole('listitem').filter((row) =>
    row.className.includes('is-scheduled'),
  );

  scrollIntoView(first, second);
  await passTime(COLLECT_MS);

  expect(requests('/api/predictions')).toEqual(['/api/predictions?matchIds=sim:2,sim:3']);
  expect(first?.textContent).toContain('ARS 50%');
  expect(third?.textContent).not.toContain('%');

  // Known ones are not loaded again when they come back.
  scrollOut(first);
  scrollIntoView(first, third);
  await passTime(COLLECT_MS);
  expect(requests('/api/predictions').slice(1)).toEqual(['/api/predictions?matchIds=sim:4']);
});
