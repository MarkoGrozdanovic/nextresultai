// The site is in English, so the formats are fixed. The time zone is the one of the browser.
const timeFormat = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit' });
const shortDateFormat = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short' });
const longDateFormat = new Intl.DateTimeFormat('en-GB', {
  weekday: 'long',
  day: 'numeric',
  month: 'long',
});
const countFormat = new Intl.NumberFormat('en-GB');

/** "20:00" */
export const formatTime = (iso: string) => timeFormat.format(new Date(iso));

/** "23 Dec" */
export const formatShortDate = (date: Date) => shortDateFormat.format(date);

/** "Wednesday 23 December" */
export const formatLongDate = (date: Date) => longDateFormat.format(date);

/** "2,164" */
export const formatCount = (count: number) => countFormat.format(count);
