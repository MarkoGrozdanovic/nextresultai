import type { Prediction } from './api/predictions';

/** A pre-match prediction of a football match for tests. */
export function testPrediction(overrides: Partial<Prediction> = {}): Prediction {
  return {
    matchId: 'sim:1',
    occurredAt: null,
    probabilities: { homeWin: 0.5, draw: 0.3, awayWin: 0.2 },
    expectedScore: { home: 1.75, away: 0.95 },
    mostLikelyScore: { home: 1, away: 0 },
    ...overrides,
  };
}
