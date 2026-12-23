import { render, screen } from '@testing-library/react';
import { expect, test } from 'vitest';
import { Score } from './Score';

test('does not flash the first score', () => {
  render(<Score value={0} />);
  expect(screen.getByText('0').classList).not.toContain('flash');
});

test('flashes when the score changes', () => {
  const { rerender } = render(<Score value={0} />);
  rerender(<Score value={1} />);
  expect(screen.getByText('1').classList).toContain('flash');
});

test('starts the flash again on every change', () => {
  const { rerender } = render(<Score value={1} />);
  rerender(<Score value={2} />);
  const first = screen.getByText('2');
  rerender(<Score value={3} />);
  // A new element restarts the CSS animation, the old one would keep its finished animation.
  expect(screen.getByText('3')).not.toBe(first);
});

test('does not flash again when the same score is rendered once more', () => {
  const { rerender } = render(<Score value={1} />);
  rerender(<Score value={1} />);
  expect(screen.getByText('1').classList).not.toContain('flash');
});
