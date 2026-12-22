import type { Match, Team } from '../api/matches';
import { LiveDot } from './LiveDot';
import { Monogram } from './Monogram';
import { Score } from './Score';
import { SportIcon } from './SportIcon';

/** A large scoreboard for one match in play. */
export function LiveCard({ match }: { match: Match }) {
  const halftime = match.status === 'HALFTIME';
  return (
    <article
      className={`live-card sport-${match.sport.toLowerCase()}`}
      aria-label={`${match.home.name} against ${match.away.name}`}
    >
      <header className="live-card-top">
        <SportIcon sport={match.sport} />
        <span className="live-card-league" title={`${match.league.name}, ${match.league.country}`}>
          {match.league.name}
        </span>
        <span className={halftime ? 'live-card-clock is-break' : 'live-card-clock'}>
          {halftime ? (
            <abbr title="Halftime">HT</abbr>
          ) : (
            <>
              <LiveDot />
              {match.clock ?? 'Live'}
            </>
          )}
        </span>
      </header>
      <div className="live-card-board">
        <Side team={match.home} />
        <span className="live-card-score">
          {match.homeScore !== null && match.awayScore !== null ? (
            <Score home={match.homeScore} away={match.awayScore} className="score-value big" />
          ) : (
            <span className="score-value big pending">– –</span>
          )}
        </span>
        <Side team={match.away} />
      </div>
      <footer className="prediction-slot">
        <span className="prediction-label">AI prediction</span>
        <span className="prediction-soon">Prediction coming soon</span>
      </footer>
    </article>
  );
}

function Side({ team }: { team: Team }) {
  return (
    <span className="live-card-side">
      <Monogram name={team.name} />
      <span className="team-name" title={team.name}>
        {team.name}
      </span>
    </span>
  );
}
