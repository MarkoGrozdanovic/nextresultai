import type { Match, Sport } from './api/matches';

/** The keys of the sport filter: a sport, or ALL for no filter. */
export type SportKey = Sport | 'ALL';

export type SportCounts = Partial<Record<SportKey, number>>;

/**
 * The number of today's matches per filter option that these matches tell. Without a filter, they
 * tell all three counts. With a filter, they tell only the count of that sport, because the server
 * sent no other matches.
 */
export function countSports(sport: Sport | undefined, today: Match[]): SportCounts {
  if (sport) {
    return { [sport]: today.length };
  }
  const count = (wanted: Sport) => today.filter((match) => match.sport === wanted).length;
  return { ALL: today.length, FOOTBALL: count('FOOTBALL'), BASKETBALL: count('BASKETBALL') };
}
