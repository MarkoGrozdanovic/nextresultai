import { act, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { Match } from '../api/matches';
import type { Prediction } from '../api/predictions';
import { testMatch } from '../testMatch';
import { testPrediction } from '../testPrediction';
import { MatchPanel } from './MatchPanel';

const fetchMock = vi.fn<(url: string) => Promise<Response>>();

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock);
  vi.spyOn(console, 'error').mockImplementation(() => undefined);
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

async function renderPanel(match: Match, prediction?: Prediction) {
  const watch = vi.fn(() => () => undefined);
  await act(async () => {
    render(
      <MatchPanel
        match={match}
        prediction={prediction}
        isModal={false}
        onClose={() => undefined}
        onUpcomingVisible={watch}
        live={undefined}
        firstDraft={undefined}
        onDraft={() => undefined}
        onSignIn={() => undefined}
      />,
    );
  });
  return watch;
}

function timelineIs(...homeWins: number[]) {
  const timeline = homeWins.map((homeWin, i) => ({
    ...testPrediction({ probabilities: { homeWin, draw: 0, awayWin: 1 - homeWin } }),
    occurredAt: `2026-12-21T19:0${i}:00Z`,
    trigger: i === 0 ? 'MATCH_STARTED' : 'SCORE_CHANGED',
  }));
  fetchMock.mockImplementation(async (url) =>
    Response.json(url.startsWith('/api/comments') ? { comments: [], nextCursor: null } : timeline),
  );
}

const chances = () =>
  [...document.querySelectorAll('.chances p')].map((chance) => chance.textContent);

test('an upcoming match shows the kickoff, its chances and the expected final', async () => {
  timelineIs();
  const watch = await renderPanel(testMatch(), testPrediction());

  expect(screen.getByText('20:00')).toBeDefined();
  expect(chances()).toEqual(['50%ARS', '30%Draw', '20%CHE']);
  expect(screen.getByText(/Expected final/).textContent).toBe('Expected final 2–1');
  // Its row may be off the screen, so the panel asks for the prediction itself.
  expect(watch).toHaveBeenCalledWith('sim:1');
});

test('a finished match shows the chances from the kickoff, not the certain result', async () => {
  timelineIs(0.6, 1);
  const match = testMatch({ status: 'FINISHED', homeScore: 1, awayScore: 0, sport: 'BASKETBALL' });
  await renderPanel(match, testPrediction({ occurredAt: '2026-12-21T19:01:00Z' }));

  expect(fetchMock.mock.calls.map(([url]) => url)).toContain('/api/predictions/sim%3A1/timeline');
  expect(screen.getByText('Win probability at kickoff')).toBeDefined();
  expect(chances()).toEqual(['60%ARS', '40%CHE']);
  expect(screen.getByRole('slider')).toBeDefined();
});

test('keeps the score when the timeline cannot be loaded', async () => {
  fetchMock.mockImplementation(async () => new Response(null, { status: 503 }));
  await renderPanel(testMatch({ status: 'LIVE', homeScore: 2, awayScore: 1 }), testPrediction());

  expect(screen.getByText('Could not load the timeline.')).toBeDefined();
  expect(screen.getByText('2')).toBeDefined();
  expect(screen.queryByRole('alert')).toBeNull();
});
