import type { Sport } from '../api/matches';
import type { SportCounts } from '../sportCounts';
import type { Connection } from '../useLiveUpdates';
import { LiveDot } from './LiveDot';
import { Logo } from './Logo';
import { SportFilter } from './SportFilter';

interface Props {
  sport: Sport | undefined;
  onSelectSport: (sport: Sport | undefined) => void;
  counts: SportCounts;
  /** Matches in play, or undefined before the first answer. */
  liveCount: number | undefined;
  /** The state of the live gateway connection. */
  connection: Connection;
}

const CONNECTION_LABELS: Record<Connection, string> = {
  connecting: 'Connecting…',
  connected: 'Connected',
  reconnecting: 'Reconnecting…',
};

export function Header({ sport, onSelectSport, counts, liveCount, connection }: Props) {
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
          <div className="live-status">
            {liveCount !== undefined && (
              <span className={liveCount > 0 ? 'live-counter is-on' : 'live-counter'}>
                {liveCount > 0 && <LiveDot decorative />}
                {liveCount} live
              </span>
            )}
            <span className={`connection is-${connection}`}>{CONNECTION_LABELS[connection]}</span>
          </div>
        </div>
        <SportFilter selected={sport} onSelect={onSelectSport} counts={counts} />
      </div>
    </header>
  );
}
