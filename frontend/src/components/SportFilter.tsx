import type { Sport } from '../api/matches';
import type { SportCounts, SportKey } from '../sportCounts';

const OPTIONS: { label: string; sport: Sport | undefined; key: SportKey }[] = [
  { label: 'All', sport: undefined, key: 'ALL' },
  { label: 'Football', sport: 'FOOTBALL', key: 'FOOTBALL' },
  { label: 'Basketball', sport: 'BASKETBALL', key: 'BASKETBALL' },
];

interface Props {
  selected: Sport | undefined;
  onSelect: (sport: Sport | undefined) => void;
  /** Today's matches per option, as far as they are known. */
  counts: SportCounts;
}

/** Segmented chips. The count is a description, so the button keeps the plain sport as its name. */
export function SportFilter({ selected, onSelect, counts }: Props) {
  return (
    <div className="sport-filter" role="group" aria-label="Sport">
      {OPTIONS.map(({ label, sport, key }) => {
        const count = counts[key];
        const countId = `sport-count-${key}`;
        return (
          <button
            key={key}
            type="button"
            className={`chip-button sport-${key.toLowerCase()}`}
            aria-pressed={sport === selected}
            aria-describedby={count === undefined ? undefined : countId}
            onClick={() => onSelect(sport)}
          >
            {label}
            {count !== undefined && (
              <span className="chip-count" aria-hidden="true">
                {count}
              </span>
            )}
            {count !== undefined && (
              <span id={countId} hidden>
                {count} matches today
              </span>
            )}
          </button>
        );
      })}
    </div>
  );
}
