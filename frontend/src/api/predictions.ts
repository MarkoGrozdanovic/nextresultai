import { getJson } from './http';
import type { MatchEventType } from './live';

/** The JSON of the prediction service. Keep it equal to the response records there. */

export interface Forecast {
  /** They add up to 1. In basketball, draw is always 0. */
  probabilities: { homeWin: number; draw: number; awayWin: number };
  /** Average goals or points at the end of the match, with decimals. */
  expectedScore: { home: number; away: number };
  mostLikelyScore: { home: number; away: number };
}

/** The same as LatestPredictionResponse. */
export interface Prediction extends Forecast {
  matchId: string;
  /** Time of the match event behind a live prediction, ISO 8601 in UTC. Null before the match. */
  occurredAt: string | null;
}

/** One step of the timeline. The same as LivePredictionResponse. */
export interface TimelinePoint extends Forecast {
  occurredAt: string;
  /** What happened in the match. Undefined for a pushed prediction, which the page adds itself. */
  trigger?: MatchEventType;
}

/** The most ids that the prediction service accepts in one request. */
export const MAX_MATCH_IDS = 100;

/** The latest prediction of each match, live or pre-match. Unknown matches are left out. */
export function fetchPredictions(matchIds: string[]): Promise<Prediction[]> {
  return getJson('/api/predictions', { matchIds: matchIds.join(',') });
}

/** All live predictions of one match, oldest first. Empty before the match starts. */
export function fetchTimeline(matchId: string, signal?: AbortSignal): Promise<TimelinePoint[]> {
  return getJson(`/api/predictions/${encodeURIComponent(matchId)}/timeline`, {}, signal);
}
