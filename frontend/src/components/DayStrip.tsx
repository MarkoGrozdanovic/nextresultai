import { dateOf, DAYS, type Day } from '../day';
import { formatShortDate } from '../format';

interface Props {
  selected: Day;
  onSelect: (day: Day) => void;
}

export function DayStrip({ selected, onSelect }: Props) {
  return (
    <div className="day-strip" role="group" aria-label="Day">
      {DAYS.map(({ day, label }) => (
        <button
          key={day}
          type="button"
          aria-pressed={day === selected}
          onClick={() => onSelect(day)}
        >
          {label} <span className="day-date">{formatShortDate(dateOf(day))}</span>
        </button>
      ))}
    </div>
  );
}
