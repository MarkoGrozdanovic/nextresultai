import { expect, test } from 'vitest';
import { dateParam } from './day';

const newYear = new Date(2027, 0, 1, 0, 5);

test('today has no date, because the match service knows it', () => {
  expect(dateParam('today', newYear)).toBeUndefined();
});

test('counts days in the local time zone and across the end of a year', () => {
  expect(dateParam('yesterday', newYear)).toBe('2026-12-31');
  expect(dateParam('tomorrow', newYear)).toBe('2027-01-02');
});

test('does not skip a day when the clocks change', () => {
  // On 28 March 2027 the clocks go forward in Belgrade, so this day has only 23 hours.
  expect(dateParam('tomorrow', new Date(2027, 2, 27, 23, 30))).toBe('2027-03-28');
  expect(dateParam('yesterday', new Date(2027, 2, 29, 0, 30))).toBe('2027-03-28');
});
