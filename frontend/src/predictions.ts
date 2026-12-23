import type { PredictionEvent } from './api/live';
import type { Sport } from './api/matches';
import type { Forecast, Prediction } from './api/predictions';

/** The latest known prediction of each match, by match id. */
export type Predictions = ReadonlyMap<string, Prediction>;

/** A pushed event in the format of the REST API. */
export function fromEvent(event: PredictionEvent): Prediction {
  return {
    matchId: event.matchId,
    occurredAt: event.occurredAt,
    probabilities: { homeWin: event.homeWin, draw: event.draw, awayWin: event.awayWin },
    expectedScore: { home: event.expectedHomeScore, away: event.expectedAwayScore },
    mostLikelyScore: { home: event.likelyHomeScore, away: event.likelyAwayScore },
  };
}

/**
 * Adds predictions and replaces older ones. An answer of the REST API can arrive after a newer
 * event, so a prediction never replaces one of a later time.
 */
export function mergePredictions(known: Predictions, incoming: Prediction[]): Predictions {
  const merged = new Map(known);
  for (const prediction of incoming) {
    const old = merged.get(prediction.matchId);
    if (!old || time(prediction) >= time(old)) {
      merged.set(prediction.matchId, prediction);
    }
  }
  return merged;
}

/** A pre-match prediction is older than every live one. */
function time({ occurredAt }: Prediction): number {
  return occurredAt === null ? -Infinity : Date.parse(occurredAt);
}

export interface OutcomePercent {
  outcome: 'home' | 'draw' | 'away';
  /** Whole number for the width of a bar. */
  percent: number;
  /** The text to show, for example "64%" or "<1%". */
  label: string;
}

/**
 * The chances as whole percentages that add up to 100: home, draw and away, or only home and away
 * in basketball. Rounding each one alone could give 99 or 101, so all are rounded down and the
 * missing points go to those that lost the most. The label never says 0% for something that can still
 * happen, or 100% for something that is not certain.
 */
export function outcomePercents(prediction: Forecast, sport: Sport): OutcomePercent[] {
  const { homeWin, draw, awayWin } = prediction.probabilities;
  const exact: Omit<OutcomePercent, 'label'>[] = [
    { outcome: 'home', percent: homeWin * 100 },
    { outcome: 'draw', percent: draw * 100 },
    { outcome: 'away', percent: awayWin * 100 },
  ];
  const shown = sport === 'BASKETBALL' ? exact.filter(({ outcome }) => outcome !== 'draw') : exact;
  const lost = ({ percent }: { percent: number }) => percent - Math.floor(percent);
  const missing = 100 - shown.reduce((sum, { percent }) => sum + Math.floor(percent), 0);
  const roundedUp = shown.toSorted((a, b) => lost(b) - lost(a)).slice(0, missing);
  return shown.map((part) => {
    const percent = Math.floor(part.percent) + (roundedUp.includes(part) ? 1 : 0);
    return { outcome: part.outcome, percent, label: percentLabel(part.percent, percent) };
  });
}

function percentLabel(exact: number, rounded: number): string {
  if (exact > 0 && exact < 1) {
    return '<1%';
  }
  if (exact > 99 && exact < 100) {
    return '>99%';
  }
  return `${rounded}%`;
}

/** The team with the better chance to win, also when a draw is more likely than both. */
export function favorite(
  prediction: Forecast,
  sport: Sport,
): { side: 'home' | 'away'; label: string } {
  const { homeWin, awayWin } = prediction.probabilities;
  const side = homeWin >= awayWin ? 'home' : 'away';
  const part = outcomePercents(prediction, sport).find(({ outcome }) => outcome === side);
  return { side, label: part?.label ?? '' };
}

/**
 * The expected final score in whole goals or points, for example "2–1". A basketball match cannot
 * end in a tie, so there it is the most likely score, which is the expected one rounded, with an
 * extra point for the favorite after a tie.
 */
export function expectedFinal(prediction: Forecast, sport: Sport): string {
  const { home, away } =
    sport === 'BASKETBALL' ? prediction.mostLikelyScore : prediction.expectedScore;
  return `${Math.round(home)}–${Math.round(away)}`;
}
