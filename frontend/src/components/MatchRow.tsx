import type { CSSProperties } from 'react';
import type { Match, Team } from '../api/matches';
import { teamColor } from '../team';
import { Score } from './Score';
import { StatusChip } from './StatusChip';

// The site is in English, so the format is fixed. The time zone is the one of the browser.
const kickoffFormat = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit' });

export function formatKickoff(kickoff: string): string {
  return kickoffFormat.format(new Date(kickoff));
}

/**
 * One match on the timeline. The four cells are always home, score, away and status. The CSS places
 * them: a match without a score shows its kickoff on the time rail, one with a score shows its status
 * there.
 */
export function MatchRow({ match }: { match: Match }) {
  const hasScore = match.homeScore !== null && match.awayScore !== null;
  const classes = ['match', hasScore ? 'has-score' : 'no-score', `is-${match.status.toLowerCase()}`];
  const winner = finishedWinner(match);
  if (winner) {
    classes.push(`winner-${winner}`);
  }
  return (
    <li className={classes.join(' ')}>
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
    </li>
  );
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
