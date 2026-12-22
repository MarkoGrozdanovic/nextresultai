import type { Match } from '../api/matches';
import { LiveDot } from './LiveDot';

const OUTDATED = 'Outdated: no update arrived for this match for a long time.';

/** The status of a match as a small chip. A scheduled match has none: its kickoff says enough. */
export function StatusChip({ match }: { match: Match }) {
  switch (match.status) {
    case 'SCHEDULED':
      return null;
    case 'LIVE':
      return (
        <span className="chip chip-live">
          <LiveDot />
          {match.clock ?? 'Live'}
        </span>
      );
    case 'HALFTIME':
      return (
        <abbr className="chip chip-break" title="Halftime">
          HT
        </abbr>
      );
    case 'FINISHED':
      return (
        <abbr className="chip chip-muted" title="Finished">
          FT
        </abbr>
      );
    case 'POSTPONED':
      return <span className="chip chip-off">Postponed</span>;
    case 'CANCELLED':
      return <span className="chip chip-off">Cancelled</span>;
    case 'UNKNOWN':
      // Focusable, so that keyboard and touch users can open the explanation too.
      return (
        <abbr className="chip chip-unknown" title={OUTDATED} data-tip={OUTDATED} tabIndex={0}>
          ?
        </abbr>
      );
  }
}
