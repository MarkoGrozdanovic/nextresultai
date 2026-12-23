/** The days that the date strip offers. */
export type Day = 'yesterday' | 'today' | 'tomorrow';

export const DAYS: { day: Day; label: string }[] = [
  { day: 'yesterday', label: 'Yesterday' },
  { day: 'today', label: 'Today' },
  { day: 'tomorrow', label: 'Tomorrow' },
];

const OFFSETS: Record<Day, number> = { yesterday: -1, today: 0, tomorrow: 1 };

/** Noon of that day in the browser's time zone. Noon exists on every day, also when clocks change. */
export function dateOf(day: Day, now = new Date()): Date {
  return new Date(now.getFullYear(), now.getMonth(), now.getDate() + OFFSETS[day], 12);
}

/** The day as YYYY-MM-DD for the match service, or undefined for today, which is its default. */
export function dateParam(day: Day, now = new Date()): string | undefined {
  if (day === 'today') {
    return undefined;
  }
  const date = dateOf(day, now);
  const twoDigits = (value: number) => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${twoDigits(date.getMonth() + 1)}-${twoDigits(date.getDate())}`;
}
