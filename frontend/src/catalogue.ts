import type { League, Match, Sport } from './api/matches';
import { compareLeagues } from './listing';

export interface LeagueEntry {
  league: League;
  sport: Sport;
  count: number;
  isLive: boolean;
}

/** What the sidebar offers, with the number of matches behind every entry. */
export interface Catalogue {
  all: number;
  sports: Record<Sport, number>;
  live: number;
  countries: { country: string; leagues: LeagueEntry[] }[];
}

/** @param live the matches in play now, which another day than today does not contain */
export function catalogueOf(matches: Match[], live: Match[]): Catalogue {
  const sports: Record<Sport, number> = { FOOTBALL: 0, BASKETBALL: 0 };
  const leagues = new Map<string, LeagueEntry>();
  for (const { league, sport } of matches) {
    sports[sport]++;
    const entry = leagues.get(league.id) ?? { league, sport, count: 0, isLive: false };
    entry.count++;
    leagues.set(league.id, entry);
  }
  for (const match of live) {
    const entry = leagues.get(match.league.id);
    if (entry) {
      entry.isLive = true;
    }
  }

  const countries = new Map<string, LeagueEntry[]>();
  for (const entry of [...leagues.values()].sort((a, b) => compareLeagues(a.league, b.league))) {
    const { country } = entry.league;
    countries.set(country, [...(countries.get(country) ?? []), entry]);
  }
  return {
    all: matches.length,
    sports,
    live: live.length,
    countries: [...countries].map(([country, entries]) => ({ country, leagues: entries })),
  };
}
