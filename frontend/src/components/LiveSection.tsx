import type { LeagueMatches, Match } from '../api/matches';
import type { Predictions } from '../predictions';
import { formatKickoff } from './MatchRow';
import { EmptyState } from './States';
import { LiveCard } from './LiveCard';

interface Props {
  leagues: LeagueMatches[];
  /** The next match that has not started, to tell the visitor when the lights come on again. */
  nextMatch: Match | undefined;
  predictions: Predictions;
}

/** The scoreboards of all matches in play. */
export function LiveSection({ leagues, nextMatch, predictions }: Props) {
  const matches = leagues.flatMap((league) => league.matches);
  return (
    <section className="section" aria-labelledby="live-title">
      <div className="section-head">
        <h2 id="live-title">Live now</h2>
        {matches.length > 0 && <span className="section-count">{matches.length}</span>}
      </div>
      {matches.length === 0 ? (
        <EmptyState
          title="No matches are live right now."
          text={
            nextMatch
              ? `Next kickoff ${formatKickoff(nextMatch.kickoff)}: ${nextMatch.home.name} against ${nextMatch.away.name}.`
              : 'The floodlights are off. Check the timeline below for today.'
          }
        />
      ) : (
        <ul className="live-grid">
          {matches.map((match) => (
            <li key={match.id}>
              <LiveCard match={match} prediction={predictions.get(match.id)} />
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
