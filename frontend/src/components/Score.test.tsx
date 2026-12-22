import { render, screen } from '@testing-library/react';
import { expect, test } from 'vitest';
import { Score } from './Score';

test('does not flash the first score', () => {
  render(<Score home={0} away={0} />);
  expect(screen.getByText('0 - 0').classList).not.toContain('flash');
});

test('flashes when the score changes', () => {
  const { rerender } = render(<Score home={0} away={0} />);
  rerender(<Score home={1} away={0} />);
  expect(screen.getByText('1 - 0').classList).toContain('flash');
});

test('starts the flash again on every change', () => {
  const { rerender } = render(<Score home={1} away={0} />);
  rerender(<Score home={1} away={1} />);
  const first = screen.getByText('1 - 1');
  rerender(<Score home={2} away={1} />);
  // A new element restarts the CSS animation, the old one would keep its finished animation.
  expect(screen.getByText('2 - 1')).not.toBe(first);
});

test('does not flash again when the same score is rendered once more', () => {
  const { rerender } = render(<Score home={1} away={0} />);
  rerender(<Score home={1} away={0} />);
  expect(screen.getByText('1 - 0').classList).not.toContain('flash');
});
