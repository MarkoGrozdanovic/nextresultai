import { useState, type KeyboardEvent, type PointerEvent } from 'react';
import type { MatchEventType } from '../api/live';
import type { MatchStatus, Sport } from '../api/matches';
import type { TimelinePoint } from '../api/predictions';
import { formatTime } from '../format';
import { outcomePercents } from '../predictions';

interface Props {
  /** Undefined until they are loaded. */
  points: TimelinePoint[] | undefined;
  failed: boolean;
  sport: Sport;
  status: MatchStatus;
}

/** What to say about a point besides its chance. A change of the clock alone says nothing. */
const TRIGGER_LABELS: Partial<Record<MatchEventType, string>> = {
  MATCH_STARTED: 'Kickoff',
  SCORE_CHANGED: 'Score change',
  MATCH_FINISHED: 'Full time',
};

/** The home team's chance to win during the match, or a short text when there is no line to draw. */
export function TimelineChart({ points, failed, sport, status }: Props) {
  if (!points) {
    return failed ? (
      <p className="chart-note">Could not load the timeline.</p>
    ) : (
      <div className="skeleton chart-skeleton" aria-hidden="true" />
    );
  }
  if (points.length < 2) {
    return (
      <p className="chart-note">
        {status === 'SCHEDULED' || status === 'LIVE' || status === 'HALFTIME'
          ? 'The line starts to move after kickoff.'
          : 'There is no timeline for this match.'}
      </p>
    );
  }
  return <Chart points={points} sport={sport} finished={status === 'FINISHED'} />;
}

interface ChartProps {
  points: TimelinePoint[];
  sport: Sport;
  finished: boolean;
}

/**
 * The line is drawn in a box of 100 x 100 units that stretches to the available width. Dots and labels
 * are HTML on top, because they must not stretch.
 */
function Chart({ points, sport, finished }: ChartProps) {
  // The point under the pointer, or undefined to follow the latest one.
  const [active, setActive] = useState<number>();
  const places = placesOf(points);
  const last = points.length - 1;
  const shown = Math.min(active ?? last, last);
  const point = points[shown];
  const place = places[shown];
  if (!point || !place) {
    return null;
  }
  const chance = outcomePercents(point, sport)[0]?.label ?? '';
  const event = point.trigger && TRIGGER_LABELS[point.trigger];
  const time = formatTime(point.occurredAt);

  const followPointer = (pointer: PointerEvent<HTMLElement>) => {
    const box = pointer.currentTarget.getBoundingClientRect();
    setActive(nearest(places, ((pointer.clientX - box.left) / box.width) * 100));
  };
  const followKeys = (key: KeyboardEvent) => {
    const target = { ArrowLeft: shown - 1, ArrowRight: shown + 1, Home: 0, End: last }[key.key];
    if (target !== undefined) {
      key.preventDefault();
      setActive(Math.max(0, Math.min(last, target)));
    }
  };

  const line = linePath(places);
  return (
    <div className="chart">
      <p className="chart-readout">
        <b>{chance}</b> {event ? `${event}, ${time}` : time}
      </p>
      <div
        className="chart-plot"
        // A slider lets the keyboard and screen readers walk through every point.
        role="slider"
        tabIndex={0}
        aria-label="Home win probability over time"
        aria-valuemin={0}
        aria-valuemax={last}
        aria-valuenow={shown}
        aria-valuetext={[chance, event, time].filter(Boolean).join(', ')}
        onPointerMove={followPointer}
        onPointerDown={followPointer}
        onPointerLeave={() => setActive(undefined)}
        onKeyDown={followKeys}
        onBlur={() => setActive(undefined)}
      >
        <svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true">
          <path className="chart-grid" d="M0 0H100M0 50H100M0 100H100" />
          <path className="chart-area" d={`${line}V100H0Z`} />
          <path className="chart-line" d={line} />
        </svg>
        {active !== undefined && (
          <span className="chart-crosshair" style={{ left: `${place.x}%` }} />
        )}
        <span className="chart-point" style={{ left: `${place.x}%`, top: `${place.y}%` }} />
        {[100, 50, 0].map((percent) => (
          <span key={percent} className="chart-tick" style={{ top: `${100 - percent}%` }}>
            {percent}%
          </span>
        ))}
      </div>
      <div className="chart-axis">
        <span>{formatTime(points[0]?.occurredAt ?? point.occurredAt)}</span>
        <span>{finished ? 'Full time' : 'Now'}</span>
      </div>
    </div>
  );
}

export interface Place {
  x: number;
  y: number;
}

/** Places the points in the box: x by time, y by the chance of the home team, 100% at the top. */
export function placesOf(points: TimelinePoint[]): Place[] {
  const times = points.map(({ occurredAt }) => Date.parse(occurredAt));
  const start = times[0] ?? 0;
  const duration = (times.at(-1) ?? 0) - start || 1;
  return points.map(({ probabilities }, i) => ({
    x: (((times[i] ?? start) - start) / duration) * 100,
    y: (1 - probabilities.homeWin) * 100,
  }));
}

/** A line with steps: a chance is valid until the next event, so a goal is a jump and not a slope. */
export function linePath(places: Place[]): string {
  const [first, ...rest] = places.map(({ x, y }) => ({ x: x.toFixed(2), y: y.toFixed(2) }));
  return first ? `M${first.x} ${first.y}` + rest.map(({ x, y }) => `H${x}V${y}`).join('') : '';
}

function nearest(places: Place[], x: number): number {
  const distances = places.map((place) => Math.abs(place.x - x));
  return distances.indexOf(Math.min(...distances));
}
