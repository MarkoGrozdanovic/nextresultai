import { useEffect, useRef, type CSSProperties } from 'react';
import type { Match, Team } from '../api/matches';
import type { Prediction } from '../api/predictions';
import { favorite } from '../predictions';
import { teamColor, teamCode } from '../team';
import { Score } from './Score';
import { StatusChip } from './StatusChip';

// The site is in English, so the format is fixed. The time zone is the one of the browser.
const kickoffFormat = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit' });

export function formatKickoff(kickoff: string): string {
  return kickoffFormat.format(new Date(kickoff));
}

/** Tells that a match came on the screen. The returned function tells that it left. */
export type WatchVisible = (matchId: string) => () => void;

interface Props {
  match: Match;
  /** Shown only before the match starts. Without it, the row has no hint. */
  prediction?: Prediction;
  onUpcomingVisible?: WatchVisible | undefined;
}

/**
 * One match on the timeline. The four cells are always home, score, away and status. The CSS places
 * them: a match without a score shows its kickoff on the time rail, one with a score shows its status
 * there. An upcoming match can have a fifth cell with its favorite.
 */
export function MatchRow({ match, prediction, onUpcomingVisible }: Props) {
  const upcoming = match.status === 'SCHEDULED';
  const row = useRef<HTMLLIElement>(null);
  useEffect(() => {
    if (!upcoming || !onUpcomingVisible || !row.current) {
      return;
    }
    return whileOnScreen(row.current, () => onUpcomingVisible(match.id));
  }, [upcoming, onUpcomingVisible, match.id]);

  const hasScore = match.homeScore !== null && match.awayScore !== null;
  const classes = ['match', hasScore ? 'has-score' : 'no-score', `is-${match.status.toLowerCase()}`];
  const winner = finishedWinner(match);
  if (winner) {
    classes.push(`winner-${winner}`);
  }
  return (
    <li ref={row} className={classes.join(' ')}>
      <TeamName team={match.home} side="home" />
      <span className="score">
        {match.homeScore !== null && match.awayScore !== null ? (
          <Score home={match.homeScore} away={match.awayScore} />
        ) : (
          <time dateTime={match.kickoff}>{formatKickoff(match.kickoff)}</time>
        )}
      </span>
      <TeamName team={match.away} side="away" />
      <span className="status">
        <StatusChip match={match} />
      </span>
      {upcoming && prediction && <FavoriteHint match={match} prediction={prediction} />}
    </li>
  );
}

function FavoriteHint({ match, prediction }: { match: Match; prediction: Prediction }) {
  const { side, percent } = favorite(prediction, match.sport);
  const name = match[side].name;
  return (
    <span className="hint" title={`${name} wins with a chance of ${percent}%`}>
      {teamCode(name)} <b>{percent}%</b>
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

function TeamName({ team, side }: { team: Team; side: 'home' | 'away' }) {
  const style = { '--team-color': teamColor(team.name) } as CSSProperties;
  return (
    <span className={`team ${side}`} style={style}>
      <span className="team-name" title={team.name}>
        {team.name}
      </span>
    </span>
  );
}

/** The side that won a finished match, or undefined for a draw and for every other status. */
export function finishedWinner(match: Match): 'home' | 'away' | undefined {
  if (match.status !== 'FINISHED' || match.homeScore === null || match.awayScore === null) {
    return undefined;
  }
  if (match.homeScore === match.awayScore) {
    return undefined;
  }
  return match.homeScore > match.awayScore ? 'home' : 'away';
}
