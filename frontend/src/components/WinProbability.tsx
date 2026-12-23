import type { CSSProperties } from 'react';
import type { Match } from '../api/matches';
import type { Prediction } from '../api/predictions';
import { expectedFinal, outcomePercents, type OutcomePercent } from '../predictions';
import { teamColor } from '../team';

interface Props {
  match: Match;
  /** Undefined until it is loaded, which shows a skeleton. */
  prediction: Prediction | undefined;
}

/** The chances of both teams as one bar in their colors, and the score the model expects. */
export function WinProbability({ match, prediction }: Props) {
  return (
    <div className="win-probability">
      <h3 className="win-probability-title">Win probability</h3>
      {prediction ? (
        <>
          <Bar match={match} parts={outcomePercents(prediction, match.sport)} />
          <p className="expected-final">
            Expected final <b>{expectedFinal(prediction, match.sport)}</b>
          </p>
        </>
      ) : (
        <>
          <div className="skeleton-bar probability" aria-hidden="true" />
          <div className="skeleton-bar probability-text" aria-hidden="true" />
        </>
      )}
    </div>
  );
}

/** The keys stay the same between updates, so the parts stay mounted and their width can move. */
function Bar({ match, parts }: { match: Match; parts: OutcomePercent[] }) {
  const names = { home: match.home.name, draw: 'Draw', away: match.away.name };
  return (
    <>
      <div className="probability-bar" aria-hidden="true">
        {parts.map(({ outcome, percent }) => (
          <span
            key={outcome}
            className={`probability-part ${outcome}`}
            style={partStyle(percent, outcome === 'draw' ? undefined : names[outcome])}
          />
        ))}
      </div>
      <div className="probability-values">
        {parts.map(({ outcome, percent }) => (
          <span key={outcome} className={outcome}>
            <span className={outcome === 'draw' ? undefined : 'visually-hidden'}>
              {names[outcome]}{' '}
            </span>
            {percent}%
          </span>
        ))}
      </div>
    </>
  );
}

function partStyle(percent: number, team: string | undefined): CSSProperties {
  const color = team === undefined ? {} : { '--team-color': teamColor(team) };
  return { width: `${percent}%`, ...color } as CSSProperties;
}
