import type { Sport } from '../api/matches';

interface Props {
  sport: Sport;
  /** Next to the name of the sport, the icon only decorates. */
  decorative?: boolean;
}

/** A small ball. It tells the sport to screen readers too, because a league name often does not. */
export function SportIcon({ sport, decorative = false }: Props) {
  return (
    <svg
      className="sport-icon"
      viewBox="0 0 16 16"
      {...(decorative
        ? { 'aria-hidden': true }
        : { role: 'img', 'aria-label': sport === 'FOOTBALL' ? 'Football' : 'Basketball' })}
    >
      <circle cx="8" cy="8" r="6.25" />
      {sport === 'FOOTBALL' ? (
        <path d="M8 5.3 10.6 7.2 9.6 10.2H6.4L5.4 7.2ZM8 5.3V1.8M10.6 7.2l3.3-1.1M9.6 10.2l2 2.8M6.4 10.2l-2 2.8M5.4 7.2 2.1 6.1" />
      ) : (
        <path d="M1.8 8h12.4M8 1.8v12.4M3.6 3.6c2.4 2.4 2.4 6.4 0 8.8M12.4 3.6c-2.4 2.4-2.4 6.4 0 8.8" />
      )}
    </svg>
  );
}
