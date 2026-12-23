import { useId, useState } from 'react';
import type { LeagueMatches } from '../api/matches';
import type { Predictions } from '../predictions';
import { MatchRow, type WatchVisible } from './MatchRow';
import { SportIcon } from './SportIcon';

interface Props extends LeagueMatches {
  predictions: Predictions;
  onUpcomingVisible: WatchVisible | undefined;
}

/**
 * The matches of one league on the timeline. The whole league can be collapsed, and finished
 * matches are hidden at first, because most visitors look for what is on now and next.
 */
export function LeagueGroup({ league, matches, predictions, onUpcomingVisible }: Props) {
  const [open, setOpen] = useState(true);
  const [showFinished, setShowFinished] = useState(false);
  const listId = useId();

  const finished = matches.filter((match) => match.status === 'FINISHED');
  const visible = showFinished ? matches : matches.filter((match) => match.status !== 'FINISHED');
  const sport = matches[0]?.sport;

  return (
    <div className={open ? 'league is-open' : 'league'}>
      <h3 className="league-head">
        <button
          type="button"
          className="league-toggle"
          aria-expanded={open}
          aria-controls={listId}
          onClick={() => setOpen(!open)}
        >
          {sport && <SportIcon sport={sport} />}
          <span className="league-name">{league.name}</span>
          <span className="league-country">{league.country}</span>
          <span className="league-count" aria-label={`${matches.length} matches`}>
            {matches.length}
          </span>
          <svg className="chevron" viewBox="0 0 16 16" aria-hidden="true">
            <path d="m4 6 4 4 4-4" />
          </svg>
        </button>
      </h3>
      {open && (
        <div id={listId}>
          {finished.length > 0 && (
            <button
              type="button"
              className="finished-toggle"
              aria-expanded={showFinished}
              onClick={() => setShowFinished(!showFinished)}
            >
              {showFinished ? 'Hide finished' : `Show ${finished.length} finished`}
            </button>
          )}
          {visible.length > 0 && (
            <ul className="timeline">
              {visible.map((match) => (
                <MatchRow
                  key={match.id}
                  match={match}
                  prediction={predictions.get(match.id)}
                  onUpcomingVisible={onUpcomingVisible}
                />
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
