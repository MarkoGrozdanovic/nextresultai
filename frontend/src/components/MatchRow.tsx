import { memo, useEffect, useRef } from 'react';
import type { Match } from '../api/matches';
import type { Prediction } from '../api/predictions';
import { formatTime } from '../format';
import { isInPlay } from '../listing';
import { favorite, outcomePercents } from '../predictions';
import { clockText, finishedWinner } from '../status';
import { Monogram } from './Monogram';
import { ProbabilityLine } from './ProbabilityLine';
import { Score } from './Score';

/** Tells that a match came on the screen. The returned function tells that it left. */
export type WatchVisible = (matchId: string) => () => void;

interface Props {
  match: Match;
  /** Shown before and during the match. Without it, the row only has no line and no favorite. */
  prediction?: Prediction | undefined;
  selected?: boolean;
  /** Names the league above the teams, for a list that mixes leagues. */
  showLeague?: boolean;
  onSelect: (matchId: string) => void;
  onUpcomingVisible?: WatchVisible | undefined;
}

/** The id of the row's button, which gets the focus back when the detail panel closes. */
export const rowId = (matchId: string) => `match-${matchId}`;

/** One match. The whole row is a button that opens the details. */
export const MatchRow = memo(function MatchRow({
  match,
  prediction,
  selected = false,
  showLeague = false,
  onSelect,
  onUpcomingVisible,
}: Props) {
  const upcoming = match.status === 'SCHEDULED';
  const row = useRef<HTMLLIElement>(null);
  useEffect(() => {
    if (!upcoming || !onUpcomingVisible || !row.current) {
      return;
    }
    return whileOnScreen(row.current, () => onUpcomingVisible(match.id));
  }, [upcoming, onUpcomingVisible, match.id]);

  const forecast = upcoming || isInPlay(match) ? prediction : undefined;
  const hint = upcoming && forecast ? favorite(forecast, match.sport) : undefined;
  const winner = finishedWinner(match);
  return (
    <li ref={row} className={`match is-${match.status.toLowerCase()}`}>
      <button
        type="button"
        id={rowId(match.id)}
        className="match-button"
        aria-current={selected ? 'true' : undefined}
        onClick={() => onSelect(match.id)}
      >
        <MatchTime match={match} />
        <span className="match-body">
          {showLeague && (
            <span className="match-league">
              {match.league.name} <span aria-hidden="true">·</span> {match.league.country}
            </span>
          )}
          {(['home', 'away'] as const).map((side) => (
            <span key={side} className={winner && winner !== side ? 'team is-loser' : 'team'}>
              <Monogram name={match[side].name} />
              <span className="team-name">{match[side].name}</span>
              <TeamValue
                score={side === 'home' ? match.homeScore : match.awayScore}
                chance={hint?.side === side ? hint.label : undefined}
              />
            </span>
          ))}
        </span>
        {forecast && <ProbabilityLine parts={outcomePercents(forecast, match.sport)} />}
      </button>
    </li>
  );
});

/** The score of a team, or its chance to win if it is the favorite of an upcoming match. */
function TeamValue({ score, chance }: { score: number | null; chance: string | undefined }) {
  if (score !== null) {
    return <Score value={score} />;
  }
  return chance === undefined ? null : (
    <span className="favorite" title="Chance to win">
      <span className="visually-hidden">favorite </span>
      {chance}
    </span>
  );
}

/** The clock while the match is in play, otherwise the kickoff and how the match stands. */
function MatchTime({ match }: { match: Match }) {
  if (isInPlay(match)) {
    // A basketball clock like "Q2 04:31" has two parts, one for each line.
    const [first, ...rest] = clockText(match).split(' ');
    return (
      <span className="match-time is-live">
        <span>
          <span className="visually-hidden">Live </span>
          {first}
        </span>
        {rest.length > 0 && <span className="match-status"> {rest.join(' ')}</span>}
      </span>
    );
  }
  return (
    <span className="match-time">
      <time dateTime={match.kickoff}>{formatTime(match.kickoff)}</time>
      {match.status !== 'SCHEDULED' && (
        <span className="match-status"> {clockText(match)}</span>
      )}
    </span>
  );
}

/** Calls `enter` when the element comes on the screen, and the function it returned when it leaves. */
function whileOnScreen(element: Element, enter: () => () => void): () => void {
  let leave: (() => void) | undefined;
  const observer = new IntersectionObserver((entries) => {
    const visible = entries.at(-1)?.isIntersecting ?? false;
    if (visible) {
      leave ??= enter();
    } else {
      leave?.();
      leave = undefined;
    }
  });
  observer.observe(element);
  return () => {
    observer.disconnect();
    leave?.();
  };
}
