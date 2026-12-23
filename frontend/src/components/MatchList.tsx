import type { Match } from '../api/matches';
import { moveFocusWithArrows } from '../arrowKeys';
import type { Listing } from '../listing';
import type { Predictions } from '../predictions';
import { LeagueSection } from './LeagueSection';
import { MatchRow, type WatchVisible } from './MatchRow';

/** One league alone has the page for itself, so it can show more than one of many. */
const ONE_OF_MANY = { before: 3, after: 5 };
const ALONE = { before: 10, after: 40 };

interface Props {
  listing: Listing;
  predictions: Predictions;
  selectedId: string | undefined;
  onSelect: (matchId: string) => void;
  onUpcomingVisible: WatchVisible;
}

/** The live matches of all leagues, then the other matches league by league. */
export function MatchList({
  listing,
  predictions,
  selectedId,
  onSelect,
  onUpcomingVisible,
}: Props) {
  const { pinned, leagues } = listing;
  const row = (match: Match, showLeague: boolean) => (
    <MatchRow
      key={match.id}
      match={match}
      prediction={predictions.get(match.id)}
      selected={match.id === selectedId}
      showLeague={showLeague}
      onSelect={onSelect}
      onUpcomingVisible={onUpcomingVisible}
    />
  );
  return (
    <div onKeyDown={moveFocusWithArrows}>
      {pinned.length > 0 && (
        <section className="league is-live" aria-labelledby="live-title">
          <header className="league-head">
            <span className="live-dot" aria-hidden="true" />
            <h2 id="live-title">Live now</h2>
            <span className="count">
              {pinned.length}
              <span className="visually-hidden"> matches</span>
            </span>
          </header>
          <ul className="matches">{pinned.map((match) => row(match, true))}</ul>
        </section>
      )}
      {leagues.map(({ league, matches }) => (
        <LeagueSection
          key={league.id}
          league={league}
          matches={matches}
          size={leagues.length === 1 ? ALONE : ONE_OF_MANY}
          renderMatch={(match) => row(match, false)}
        />
      ))}
    </div>
  );
}
