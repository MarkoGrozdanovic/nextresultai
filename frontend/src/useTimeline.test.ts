import { expect, test } from 'vitest';
import type { TimelinePoint } from './api/predictions';
import { testPrediction } from './testPrediction';
import { withLatest } from './useTimeline';

const { probabilities, expectedScore, mostLikelyScore } = testPrediction();
const kickoff: TimelinePoint = {
  occurredAt: '2026-12-21T19:00:00Z',
  trigger: 'MATCH_STARTED',
  probabilities,
  expectedScore,
  mostLikelyScore,
};

test('adds a pushed prediction that the timeline does not have yet', () => {
  const latest = testPrediction({ occurredAt: '2026-12-21T19:10:00Z' });
  expect(withLatest([kickoff], latest).map((point) => point.occurredAt)).toEqual([
    '2026-12-21T19:00:00Z',
    '2026-12-21T19:10:00Z',
  ]);
});

test('adds no pre-match prediction and nothing twice', () => {
  const points = [kickoff];
  expect(withLatest(points, undefined)).toBe(points);
  expect(withLatest(points, testPrediction())).toBe(points);
  expect(withLatest(points, testPrediction({ occurredAt: kickoff.occurredAt }))).toBe(points);
});
