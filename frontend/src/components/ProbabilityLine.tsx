import type { OutcomePercent } from '../predictions';

/**
 * The chances as one segmented line: home, draw, away. It is only a picture, so the numbers must be
 * in text nearby. The keys stay the same between updates, so the segments can move.
 */
export function ProbabilityLine({ parts }: { parts: OutcomePercent[] }) {
  return (
    <span className="probability-line" aria-hidden="true">
      {parts
        .filter(({ percent }) => percent > 0)
        .map(({ outcome, percent }) => (
          <span key={outcome} className={`segment ${outcome}`} style={{ flexGrow: percent }} />
        ))}
    </span>
  );
}
