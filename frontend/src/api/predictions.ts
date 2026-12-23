import { getJson } from './http';

/** The JSON of the prediction service. Keep it equal to LatestPredictionResponse there. */
export interface Prediction {
  matchId: string;
  /** Time of the match event behind a live prediction, ISO 8601 in UTC. Null before the match. */
  occurredAt: string | null;
  /** They add up to 1. In basketball, draw is always 0. */
  probabilities: { homeWin: number; draw: number; awayWin: number };
  /** Average goals or points at the end of the match, with decimals. */
  expectedScore: { home: number; away: number };
  mostLikelyScore: { home: number; away: number };
}

/** The most ids that the prediction service accepts in one request. */
export const MAX_MATCH_IDS = 100;

/** The latest prediction of each match, live or pre-match. Unknown matches are left out. */
export function fetchPredictions(matchIds: string[]): Promise<Prediction[]> {
  return getJson('/api/predictions', { matchIds: matchIds.join(',') });
}
