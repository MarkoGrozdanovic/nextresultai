import { describe, expect, test } from 'vitest';
import type { PredictionEvent } from './api/live';
import { expectedFinal, favorite, fromEvent, mergePredictions, outcomePercents } from './predictions';
import { testPrediction } from './testPrediction';

function chances(homeWin: number, draw: number, awayWin: number) {
  return testPrediction({ probabilities: { homeWin, draw, awayWin } });
}

describe('outcomePercents', () => {
  test.each([
    // Rounded one by one, these would give 99 and 101.
    [1 / 3, 1 / 3, 1 / 3, [34, 33, 33]],
    [0.335, 0.335, 0.33, [34, 33, 33]],
    [0.4549, 0.2628, 0.2823, [46, 26, 28]],
    [1, 0, 0, [100, 0, 0]],
    [0.58, 0.29, 0.13, [58, 29, 13]],
  ])('of %d, %d and %d add up to 100', (home, draw, away, expected) => {
    const percents = outcomePercents(chances(home, draw, away), 'FOOTBALL').map((p) => p.percent);
    expect(percents).toEqual(expected);
    expect(percents.reduce((a, b) => a + b)).toBe(100);
  });

  test('leave out the draw in basketball', () => {
    expect(outcomePercents(chances(0.625, 0, 0.375), 'BASKETBALL')).toEqual([
      { outcome: 'home', percent: 63, label: '63%' },
      { outcome: 'away', percent: 37, label: '37%' },
    ]);
  });

  test.each([
    [0.9935, 0.006, 0.0005, ['>99%', '<1%', '<1%']],
    // Rounded, 0.7 would be 1, but it is still less than 1.
    [0.986, 0.007, 0.007, ['98%', '<1%', '<1%']],
    // After the final whistle, the result is certain.
    [1, 0, 0, ['100%', '0%', '0%']],
  ])('of %d, %d and %d are shown as %s', (home, draw, away, labels) => {
    const parts = outcomePercents(chances(home, draw, away), 'FOOTBALL');
    expect(parts.map(({ label }) => label)).toEqual(labels);
  });
});

test('the favorite is the better team, also when a draw is most likely', () => {
  expect(favorite(chances(0.2, 0.5, 0.3), 'FOOTBALL')).toEqual({ side: 'away', label: '30%' });
});

test('the expected final score is rounded, and never a tie in basketball', () => {
  const prediction = testPrediction({
    expectedScore: { home: 80.4, away: 79.6 },
    mostLikelyScore: { home: 81, away: 80 },
  });
  expect(expectedFinal(prediction, 'BASKETBALL')).toBe('81–80');
  const football = testPrediction({ expectedScore: { home: 2.4, away: 0.6 } });
  expect(expectedFinal(football, 'FOOTBALL')).toBe('2–1');
});

describe('mergePredictions', () => {
  // The same event as in libs/common-events/src/test/resources/contracts/prediction-event-v1.json.
  const event: PredictionEvent = {
    version: 1,
    matchId: 'sim:1',
    occurredAt: '2026-12-19T16:07:30Z',
    trigger: 'SCORE_CHANGED',
    homeWin: 0.75,
    draw: 0.1875,
    awayWin: 0.0625,
    expectedHomeScore: 2.5,
    expectedAwayScore: 1.25,
    likelyHomeScore: 2,
    likelyAwayScore: 1,
  };

  test('an event replaces the prediction of its match and keeps the others', () => {
    const other = testPrediction({ matchId: 'sim:2' });
    const known = mergePredictions(new Map(), [testPrediction(), other]);

    const merged = mergePredictions(known, [fromEvent(event)]);

    expect(merged.get('sim:1')).toEqual({
      matchId: 'sim:1',
      occurredAt: '2026-12-19T16:07:30Z',
      probabilities: { homeWin: 0.75, draw: 0.1875, awayWin: 0.0625 },
      expectedScore: { home: 2.5, away: 1.25 },
      mostLikelyScore: { home: 2, away: 1 },
    });
    expect(merged.get('sim:2')).toBe(other);
  });

  test('a late answer never replaces a newer event', () => {
    const known = mergePredictions(new Map(), [
      fromEvent({ ...event, occurredAt: '2026-12-19T16:07:30.250Z' }),
    ]);
    const older = fromEvent({ ...event, homeWin: 0.5, draw: 0.4375 });

    expect(mergePredictions(known, [older]).get('sim:1')?.probabilities.homeWin).toBe(0.75);
    expect(mergePredictions(known, [testPrediction()]).get('sim:1')?.occurredAt).not.toBeNull();
  });
});
