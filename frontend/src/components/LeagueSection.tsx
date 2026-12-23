import { useId, useState, type ReactNode } from 'react';
import type { LeagueMatches, Match } from '../api/matches';
import { formatCount } from '../format';
import { windowOf } from '../matchWindow';
import { Icon } from './Icon';
import { SportIcon } from './SportIcon';

interface Props extends LeagueMatches {
  /** How many matches to show around the next one before the visitor asks for more. */
  size: { before: number; after: number };
  renderMatch: (match: Match) => ReactNode;
}

/** The matches of one league under a sticky header, cut around the next match. */
export function LeagueSection({ league, matches, size, renderMatch }: Props) {
  const [showEarlier, setShowEarlier] = useState(false);
  const [showLater, setShowLater] = useState(false);
  const titleId = useId();
  const { earlier, shown, later } = windowOf(matches, size);
  const sport = matches[0]?.sport;

  return (
    <section className="league" aria-labelledby={titleId}>
      <header className="league-head">
        {sport && <SportIcon sport={sport} />}
        <h2 id={titleId}>{league.name}</h2>
        <span className="league-country">{league.country}</span>
        <span className="count">
          {formatCount(matches.length)}
          <span className="visually-hidden"> matches</span>
        </span>
      </header>
      {earlier.length > 0 && (
        <MoreButton
          open={showEarlier}
          label={`${formatCount(earlier.length)} earlier`}
          onToggle={() => setShowEarlier(!showEarlier)}
        />
      )}
      <ul className="matches">
        {showEarlier && earlier.map(renderMatch)}
        {shown.map(renderMatch)}
        {showLater && later.map(renderMatch)}
      </ul>
      {later.length > 0 && (
        <MoreButton
          open={showLater}
          label={`${formatCount(later.length)} later`}
          onToggle={() => setShowLater(!showLater)}
        />
      )}
    </section>
  );
}

interface MoreButtonProps {
  open: boolean;
  label: string;
  onToggle: () => void;
}

/** It stays in place after a click, so the keyboard focus is not lost. */
function MoreButton({ open, label, onToggle }: MoreButtonProps) {
  return (
    <button type="button" className="more" aria-expanded={open} onClick={onToggle}>
      <Icon name="chevron" />
      {open ? 'Hide' : 'Show'} {label}
    </button>
  );
}
