import { fireEvent, render, screen } from '@testing-library/react';
import { expect, test } from 'vitest';
import type { TimelinePoint } from '../api/predictions';
import { testPrediction } from '../testPrediction';
import { linePath, placesOf, TimelineChart } from './TimelineChart';

function point(time: string, homeWin: number, trigger: TimelinePoint['trigger']): TimelinePoint {
  return {
    ...testPrediction({ probabilities: { homeWin, draw: 0, awayWin: 1 - homeWin } }),
    occurredAt: `2026-12-21T${time}:00Z`,
    trigger,
  };
}

const points = [
  point('19:00', 0.5, 'MATCH_STARTED'),
  point('19:30', 0.75, 'SCORE_CHANGED'),
  point('21:00', 0.996, 'CLOCK_UPDATED'),
];
const football = { failed: false, sport: 'FOOTBALL', status: 'LIVE' } as const;

test('places the points by time and draws a jump at an event, not a slope', () => {
  const places = placesOf(points.slice(0, 2).concat(point('20:00', 1, 'MATCH_FINISHED')));
  expect(places).toEqual([
    { x: 0, y: 50 },
    { x: 50, y: 25 },
    { x: 100, y: 0 },
  ]);
  expect(linePath(places)).toBe('M0.00 50.00H50.00V25.00H100.00V0.00');
});

test('shows the latest chance, and the keyboard walks through the others', () => {
  render(<TimelineChart {...football} points={points} />);
  const slider = screen.getByRole('slider', { name: 'Home win probability over time' });
  expect(slider.getAttribute('aria-valuetext')).toBe('>99%, 22:00');

  fireEvent.keyDown(slider, { key: 'ArrowLeft' });
  expect(slider.getAttribute('aria-valuetext')).toBe('75%, Score change, 20:30');
  expect(screen.getByText('75%')).toBeDefined();

  fireEvent.keyDown(slider, { key: 'Home' });
  fireEvent.keyDown(slider, { key: 'ArrowLeft' });
  expect(slider.getAttribute('aria-valuetext')).toBe('50%, Kickoff, 20:00');

  fireEvent.blur(slider);
  expect(slider.getAttribute('aria-valuetext')).toBe('>99%, 22:00');
});

test('says why there is no line', () => {
  const { rerender } = render(<TimelineChart {...football} status="SCHEDULED" points={[]} />);
  expect(screen.getByText(/after kickoff/)).toBeDefined();
  rerender(<TimelineChart {...football} status="FINISHED" points={points.slice(0, 1)} />);
  expect(screen.getByText(/no timeline/)).toBeDefined();
  rerender(<TimelineChart {...football} failed points={undefined} />);
  expect(screen.getByText(/Could not load/)).toBeDefined();
});
