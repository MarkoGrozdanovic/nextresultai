import type { Sport } from '../api/matches';

/** A small ball for the sport. It only decorates: the sport is always named in text nearby. */
export function SportIcon({ sport }: { sport: Sport }) {
  return (
    <svg className={`sport-icon ${sport.toLowerCase()}`} viewBox="0 0 16 16" aria-hidden="true">
      <circle cx="8" cy="8" r="6.5" fill="none" stroke="currentColor" strokeWidth="1.4" />
      {sport === 'FOOTBALL' ? (
        <path d="M8 5.2 10.6 7.1 9.6 10.1H6.4L5.4 7.1Z" fill="currentColor" />
      ) : (
        <path
          d="M1.5 8h13M8 1.5v13M3.4 3.4c2.4 2.4 2.4 6.8 0 9.2M12.6 3.4c-2.4 2.4-2.4 6.8 0 9.2"
          fill="none"
          stroke="currentColor"
          strokeWidth="1.1"
        />
      )}
    </svg>
  );
}
