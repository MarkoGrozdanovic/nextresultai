import type { Sport } from '../api/matches';
import type { SportCounts } from '../sportCounts';
import { LiveDot } from './LiveDot';
import { Logo } from './Logo';
import { SportFilter } from './SportFilter';

interface Props {
  sport: Sport | undefined;
  onSelectSport: (sport: Sport | undefined) => void;
  counts: SportCounts;
  /** Matches in play, or undefined before the first answer. */
  liveCount: number | undefined;
}

export function Header({ sport, onSelectSport, counts, liveCount }: Props) {
  return (
    <header className="site-header">
      <div className="header-inner">
        <div className="brand-row">
          <a className="brand" href="/" aria-label="NextResultAI, home">
            <Logo />
            <span className="wordmark" aria-hidden="true">
              NextResult<span className="wordmark-ai">AI</span>
            </span>
          </a>
          {liveCount !== undefined && (
            <span className={liveCount > 0 ? 'live-counter is-on' : 'live-counter'}>
              {liveCount > 0 && <LiveDot decorative />}
              {liveCount} live
            </span>
          )}
        </div>
        <SportFilter selected={sport} onSelect={onSelectSport} counts={counts} />
      </div>
    </header>
  );
}
