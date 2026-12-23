import type { League, LeagueMatches, Match, Sport } from './api/matches';
import type { Day } from './day';
import type { MatchData } from './liveUpdates';

/** What the visitor selected in the sidebar. */
export type View =
  | { kind: 'all' }
  | { kind: 'live' }
  | { kind: 'sport'; sport: Sport }
  | { kind: 'league'; league: League };

export function viewTitle(view: View): string {
  switch (view.kind) {
    case 'all':
      return 'All matches';
    case 'live':
      return 'Live';
    case 'sport':
      return view.sport === 'FOOTBALL' ? 'Football' : 'Basketball';
    case 'league':
      return view.league.name;
  }
}

export function sameView(a: View, b: View): boolean {
  return viewKey(a) === viewKey(b);
}

function viewKey(view: View): string {
  switch (view.kind) {
    case 'sport':
      return view.sport;
    case 'league':
      return view.league.id;
    default:
      return view.kind;
  }
}

export function isInPlay({ status }: Match): boolean {
  return status === 'LIVE' || status === 'HALFTIME';
}

/** All loaded matches in play, each one once, also those that kicked off before midnight. */
export function liveMatches(data: MatchData): Match[] {
  const live = data.live.flatMap(({ matches }) => matches);
  const known = new Set(live.map(({ id }) => id));
  return [...live, ...data.day.filter(({ id }) => !known.has(id))].filter(isInPlay);
}

/** All matches of the selected day. Today also has every match in play. */
export function matchesOf(data: MatchData, day: Day): Match[] {
  return day === 'today'
    ? [...liveMatches(data), ...data.day.filter((match) => !isInPlay(match))]
    : data.day;
}

export interface Listing {
  /** Matches in play, shown above everything else. */
  pinned: Match[];
  /** The other matches by league, in the order of the sidebar. */
  leagues: LeagueMatches[];
}

/** The matches that the list shows for the selection in the sidebar and the text in the search. */
export function listing(matches: Match[], view: View, query: string): Listing {
  const search = searchFor(query);
  const shown = matches.filter((match) => isInView(match, view) && search(match));
  return {
    pinned: shown.filter(isInPlay),
    leagues: groupByLeague(shown.filter((match) => !isInPlay(match))),
  };
}

function isInView(match: Match, view: View): boolean {
  switch (view.kind) {
    case 'all':
      return true;
    case 'live':
      return isInPlay(match);
    case 'sport':
      return match.sport === view.sport;
    case 'league':
      return match.league.id === view.league.id;
  }
}

/**
 * Finds teams, leagues and countries. Every word must appear somewhere, so "real liga" finds Real
 * Madrid in La Liga. Case and accents do not matter.
 */
function searchFor(query: string): (match: Match) => boolean {
  const words = plain(query).split(/\s+/).filter(Boolean);
  return ({ home, away, league }) => {
    if (words.length === 0) {
      return true;
    }
    const text = plain(`${home.name} ${away.name} ${league.name} ${league.country}`);
    return words.every((word) => text.includes(word));
  };
}

function plain(text: string): string {
  return text.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
}

/** Groups by league id, because two countries can have a league with the same name. */
function groupByLeague(matches: Match[]): LeagueMatches[] {
  const groups = new Map<string, LeagueMatches>();
  for (const match of matches) {
    const group = groups.get(match.league.id);
    if (group) {
      group.matches.push(match);
    } else {
      groups.set(match.league.id, { league: match.league, matches: [match] });
    }
  }
  return [...groups.values()].sort((a, b) => compareLeagues(a.league, b.league));
}

export function compareLeagues(a: League, b: League): number {
  return a.country.localeCompare(b.country, 'en') || a.name.localeCompare(b.name, 'en');
}
