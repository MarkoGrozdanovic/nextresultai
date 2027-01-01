import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest';
import type { LiveMatchUpdate, PredictionEvent } from './api/live';
import type { Match } from './api/matches';
import type { Prediction } from './api/predictions';
import { App } from './App';
import { startAuth } from './auth';
import type { PageState } from './pageState';
import { FakeIntersectionObserver, scrollIntoView, scrollOut } from './testIntersectionObserver';
import { stubMatchMedia } from './testMatchMedia';
import { testMatch } from './testMatch';
import { testPrediction } from './testPrediction';
import { logIn, UserManager } from './testOidcClient';
import { Client, connectStomp, disconnectStomp, sendStomp } from './testStompClient';
import { REFRESH_INTERVAL_MS, RELOAD_INTERVAL_MS } from './useMatches';
import { COLLECT_MS } from './usePredictions';
import { DRAWER, FULL_SCREEN_PANEL } from './useMediaQuery';

vi.mock('@stomp/stompjs', () => import('./testStompClient'));
vi.mock('oidc-client-ts', () => import('./testOidcClient'));

const fetchMock = vi.fn<(url: string) => Promise<Response>>();

beforeEach(() => {
  vi.useFakeTimers();
  vi.stubGlobal('fetch', fetchMock);
  vi.stubGlobal('IntersectionObserver', FakeIntersectionObserver);
  stubMatchMedia();
  vi.stubGlobal('scrollTo', vi.fn());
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
    if (url.endsWith('/timeline')) {
      return Response.json([]);
    }
    if (url.startsWith('/api/comments')) {
      return Response.json({ comments: [], nextCursor: null });
    }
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

/** The rows of the matches, as the text that a screen reader finds in them. */
function rows(): (string | null)[] {
  return screen.queryAllByRole('button', { name: /Arsenal|Lakers|Bayern/ }).map((row) => row.textContent);
}

function scoreOf(row: HTMLElement): (string | null)[] {
  return [...row.querySelectorAll('.score')].map((score) => score.textContent);
}

function liveRow(): HTMLElement {
  return screen.getByRole('button', { name: /Arsenal/ });
}

async function passTime(ms: number) {
  await act(() => vi.advanceTimersByTimeAsync(ms));
}

test('shows a loading message, then the live matches and the matches of today', async () => {
  serverHasOneLiveMatch();
  render(<App />);
  expect(screen.getByText('Loading matches…')).toBeDefined();

  await passTime(0);

  expect(screen.queryByText('Loading matches…')).toBeNull();
  expect(scoreOf(liveRow())).toEqual(['2', '1']);
  expect(requests('/api/matches')).toEqual([
    '/api/matches/live',
    '/api/matches?tz=Europe/Belgrade',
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
  expect(scoreOf(liveRow())).toEqual(['2', '1']);
});

test('keeps the old matches when a refresh fails', async () => {
  serverHasOneLiveMatch();
  render(<App />);
  await passTime(0);

  serverIsDown();
  await passTime(REFRESH_INTERVAL_MS);

  expect(screen.getByRole('alert').textContent).toContain('older data');
  expect(scoreOf(liveRow())).toEqual(['2', '1']);
});

test('patches a new score into the row, and only the changed score flashes', async () => {
  serverHasOneLiveMatch();
  await renderConnected();

  push(liveUpdate({ homeScore: 3, awayScore: 1, clock: "71'" }));

  expect(scoreOf(liveRow())).toEqual(['3', '1']);
  const [home, away] = liveRow().querySelectorAll('.score');
  expect(home?.className).toContain('flash');
  expect(away?.className).not.toContain('flash');
  expect(within(liveRow()).getByText("71'")).toBeDefined();
  expect(fetchMock).not.toHaveBeenCalled();
});

test('ignores an update of a match that is not on the page', async () => {
  serverHasOneLiveMatch();
  await renderConnected();

  push(liveUpdate({ matchId: 'sim:999', homeScore: 5, awayScore: 5 }));

  expect(scoreOf(liveRow())).toEqual(['2', '1']);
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

test('loads the lists at most once per interval when many matches start and end', async () => {
  serverHasOneLiveMatch();
  await renderConnected();

  for (let i = 0; i < 100; i++) {
    push(liveUpdate({ matchId: `sim:${i}`, type: i % 2 ? 'MATCH_STARTED' : 'MATCH_FINISHED' }));
    await passTime(10);
  }
  // The first event loads both lists at once, the others wait.
  expect(requests('/api/matches')).toHaveLength(2);

  // The load at the end of the interval shows what the last events changed.
  serverHas([testMatch({ status: 'LIVE', homeScore: 4, awayScore: 1 })], []);
  await passTime(RELOAD_INTERVAL_MS - 1_001);
  expect(requests('/api/matches')).toHaveLength(2);
  await passTime(1);
  expect(requests('/api/matches')).toHaveLength(4);
  expect(scoreOf(liveRow())).toEqual(['4', '1']);

  // Without new events, nothing is loaded again.
  await passTime(3 * RELOAD_INTERVAL_MS);
  expect(requests('/api/matches')).toHaveLength(4);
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

test('a live row works without predictions, and shows no error', async () => {
  serverHas([liveMatch], null);
  await renderConnected();

  expect(liveRow().querySelector('.probability-line')).toBeNull();
  expect(screen.queryByRole('alert')).toBeNull();
  expect(scoreOf(liveRow())).toEqual(['2', '1']);
});

test('patches a pushed prediction into the row and the open panel', async () => {
  serverHas([liveMatch], [testPrediction()]);
  await renderConnected();
  fireEvent.click(liveRow());
  await passTime(0);
  const panel = within(screen.getByRole('dialog'));
  expect(panel.getByText('50%', { selector: '.chances b' })).toBeDefined();

  sendStomp(
    '/topic/predictions/live',
    JSON.stringify(predictionEvent({ homeWin: 0.95, draw: 0.045, awayWin: 0.005 })),
  );
  await passTime(0);

  expect(panel.getByText('95%', { selector: '.chances b' })).toBeDefined();
  expect(panel.getByText('<1%')).toBeDefined();
  expect(panel.getByText('3–1')).toBeDefined();
  const home = liveRow().querySelector<HTMLElement>('.segment.home');
  expect(home?.style.flexGrow).toBe('95');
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
  expect(first?.textContent).toContain('favorite 50%');
  expect(third?.textContent).not.toContain('%');

  // Known ones are not loaded again when they come back.
  scrollOut(first);
  scrollIntoView(first, third);
  await passTime(COLLECT_MS);
  expect(requests('/api/predictions').slice(1)).toEqual(['/api/predictions?matchIds=sim:4']);
});

describe('filters', () => {
  const nba = { id: 'sim:nba', name: 'NBA', country: 'USA' };
  const bundesliga = { id: 'sim:78', name: 'Bundesliga', country: 'Germany' };
  const lakers = testMatch({
    id: 'sim:2',
    sport: 'BASKETBALL',
    league: nba,
    home: { id: 'sim:lal', name: 'Los Angeles Lakers' },
    away: { id: 'sim:bos', name: 'Boston Celtics' },
  });
  const bayern = testMatch({
    id: 'sim:3',
    league: bundesliga,
    home: { id: 'sim:fcb', name: 'Bayern München' },
    away: { id: 'sim:bvb', name: 'Borussia Dortmund' },
  });

  async function renderAll() {
    serverHas([liveMatch, lakers, bayern], []);
    await renderConnected();
  }

  const sidebar = () => within(screen.getByRole('navigation', { name: 'Filter matches' }));
  const filter = (name: RegExp) => fireEvent.click(sidebar().getByRole('button', { name }));
  const search = (text: string) =>
    fireEvent.change(screen.getByRole('textbox'), { target: { value: text } });

  test('the sidebar shows leagues by country with counts and a dot for live ones', async () => {
    await renderAll();

    const names = sidebar()
      .getAllByRole('button')
      .map((entry) => entry.textContent);
    expect(names).toEqual([
      'Live1 matches',
      'All matches3 matches',
      'Football2 matches',
      'Basketball1 matches',
      'Premier League1 matches',
      'Bundesliga1 matches',
      'NBA1 matches',
    ]);
    expect(sidebar().getAllByRole('img', { name: 'Live now' })).toHaveLength(1);
    expect(sidebar().getByRole('region', { name: 'Germany' }).textContent).toContain('Bundesliga');
  });

  test('a sport, a league and live filter the list without a request', async () => {
    await renderAll();
    expect(rows()).toHaveLength(3);

    filter(/^Basketball ?\d/);
    expect(rows()).toHaveLength(1);
    expect(rows()[0]).toContain('Lakers');
    expect(sidebar().getByRole('button', { current: true }).textContent).toContain('Basketball');

    filter(/Bundesliga/);
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Bundesliga');
    expect(rows()[0]).toContain('Bayern');

    filter(/^Live/);
    expect(rows()).toHaveLength(1);
    expect(rows()[0]).toContain('Arsenal');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  test('the search finds teams and leagues, without accents and case', async () => {
    await renderAll();

    search('munchen');
    expect(rows()).toHaveLength(1);
    search('NBA');
    expect(rows()[0]).toContain('Lakers');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  test('a search without a result in one league can be repeated in all', async () => {
    await renderAll();
    filter(/Bundesliga/);
    search('lakers');
    expect(rows()).toHaveLength(0);

    fireEvent.click(screen.getByRole('button', { name: 'Search all matches' }));
    expect(rows()).toHaveLength(1);
  });

  test('the date strip loads another day, and Live goes back to today', async () => {
    vi.setSystemTime(new Date('2026-12-21T12:00:00Z'));
    await renderAll();

    fireEvent.click(screen.getByRole('button', { name: /^Yesterday/ }));
    expect(screen.getByText('Loading matches…')).toBeDefined();
    await passTime(0);
    expect(requests('/api/matches')).toEqual([
      '/api/matches/live',
      '/api/matches?date=2026-12-20&tz=Europe/Belgrade',
    ]);

    filter(/^Live/);
    await passTime(0);
    expect(requests('/api/matches').at(-1)).toBe('/api/matches?tz=Europe/Belgrade');
  });

  test('on a phone the sidebar is a drawer that closes after a choice and with Escape', async () => {
    stubMatchMedia(DRAWER);
    await renderAll();
    expect(screen.queryByRole('dialog')).toBeNull();
    const menu = screen.getByRole('button', { name: 'Open menu' });

    fireEvent.click(menu);
    const drawer = within(screen.getByRole('dialog', { name: 'Filter matches' }));
    fireEvent.click(drawer.getByRole('button', { name: /NBA/ }));
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(rows()).toHaveLength(1);
    expect(document.activeElement).toBe(menu);

    fireEvent.click(menu);
    fireEvent.keyDown(document.activeElement ?? document, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  test('the arrow keys move through the matches', async () => {
    await renderAll();
    const all = screen.getAllByRole('button', { name: /Arsenal|Lakers|Bayern/ });
    all[0]?.focus();
    fireEvent.keyDown(all[0] as HTMLElement, { key: 'ArrowDown' });
    expect(document.activeElement).toBe(all[1]);
    fireEvent.keyDown(all[1] as HTMLElement, { key: 'Home' });
    expect(document.activeElement).toBe(all[0]);
  });
});

describe('detail panel', () => {
  // jsdom knows only the attribute.
  const isInert = () => document.querySelector('main')?.hasAttribute('inert');

  test('opens with a click, takes the focus, and gives it back on Escape', async () => {
    serverHas([liveMatch], [testPrediction()]);
    await renderConnected();

    fireEvent.click(liveRow());
    const panel = screen.getByRole('dialog', { name: 'Arsenal against Chelsea' });
    expect(document.activeElement).toBe(panel);
    expect(liveRow().getAttribute('aria-current')).toBe('true');
    expect(isInert()).toBe(false);

    fireEvent.keyDown(panel, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.activeElement).toBe(liveRow());
  });

  test('Escape in the search clears the text first and keeps the panel', async () => {
    serverHasOneLiveMatch();
    await renderConnected();
    fireEvent.click(liveRow());
    const search = screen.getByRole('textbox');
    fireEvent.change(search, { target: { value: 'ars' } });

    fireEvent.keyDown(search, { key: 'Escape' });
    expect((search as HTMLInputElement).value).toBe('');
    expect(screen.getByRole('dialog')).toBeDefined();
  });

  test('covers the page on a phone, so nothing behind it can get the focus', async () => {
    stubMatchMedia(DRAWER, FULL_SCREEN_PANEL);
    serverHasOneLiveMatch();
    await renderConnected();

    fireEvent.click(liveRow());
    expect(screen.getByRole('dialog').getAttribute('aria-modal')).toBe('true');
    expect(isInert()).toBe(true);

    fireEvent.click(screen.getByRole('button', { name: 'Close details' }));
    expect(isInert()).toBe(false);
  });

  test('shows a goal in the panel too', async () => {
    serverHasOneLiveMatch();
    await renderConnected();
    fireEvent.click(liveRow());

    push(liveUpdate({ homeScore: 3 }));
    expect(scoreOf(screen.getByRole('dialog'))).toEqual(['3', '1']);
  });
});

describe('login', () => {
  afterEach(() => act(() => UserManager.instance.removeUser()));

  test('the way to the login page and back keeps what the visitor saw', async () => {
    serverHasOneLiveMatch();
    logIn('fan');
    const { unmount } = render(<App />);
    await passTime(0);
    fireEvent.click(liveRow());
    await act(async () => {
      await UserManager.instance.removeUser();
      await startAuth();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Sign in to comment' }));
    const [redirect] = UserManager.instance.signinRedirects as { state: PageState }[];
    expect(redirect?.state).toMatchObject({ day: 'today', selectedId: 'sim:1' });
    unmount();

    render(<App initial={redirect?.state} />);
    await passTime(0);
    expect(screen.getByRole('dialog', { name: 'Arsenal against Chelsea' })).toBeDefined();
  });

  test('a comment survives the login page, and does not come back later', async () => {
    serverHasOneLiveMatch();
    logIn('fan');
    const { unmount } = render(<App />);
    await passTime(0);
    fireEvent.click(liveRow());
    fireEvent.change(screen.getByRole('textbox', { name: 'Your comment' }), {
      target: { value: 'What a goal!' },
    });
    await act(async () => UserManager.instance.expire());

    fireEvent.click(screen.getByRole('button', { name: 'Sign in to post' }));
    const { state } = UserManager.instance.signinRedirects.at(-1) as { state: PageState };
    unmount();

    logIn('fan');
    render(<App initial={state} />);
    await passTime(0);
    const box = () => screen.getByRole<HTMLTextAreaElement>('textbox', { name: 'Your comment' });
    expect(box().value).toBe('What a goal!');

    // As after posting it.
    fireEvent.change(box(), { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: 'Close details' }));
    fireEvent.click(liveRow());
    expect(box().value).toBe('');
  });

  test('a slash in a comment does not jump to the search', async () => {
    serverHasOneLiveMatch();
    logIn('fan');
    render(<App />);
    await passTime(0);
    fireEvent.click(liveRow());
    const box = screen.getByRole('textbox', { name: 'Your comment' });

    box.focus();
    fireEvent.keyDown(box, { key: '/' });

    expect(document.activeElement).toBe(box);
  });

  test('live comments arrive on the connection of the scores', async () => {
    serverHasOneLiveMatch();
    await renderConnected();
    fireEvent.click(liveRow());
    await passTime(0);

    sendStomp(
      '/topic/comments/sim:1',
      JSON.stringify({ type: 'COMMENT_CREATED', commentId: 7, authorName: 'fan', text: 'Goal!',
        matchId: 'sim:1', authorId: 'fan-id', createdAt: '2026-12-21T20:07:00Z' }),
    );

    expect(screen.getByText('Goal!')).toBeDefined();
  });
});
