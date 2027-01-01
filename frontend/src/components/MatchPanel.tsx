import { useEffect, useRef, type ReactNode } from 'react';
import type { LiveSession } from '../api/live';
import type { Match, Team } from '../api/matches';
import type { Forecast, Prediction } from '../api/predictions';
import { formatLongDate, formatTime } from '../format';
import { isInPlay } from '../listing';
import { expectedFinal, outcomePercents } from '../predictions';
import { finishedWinner, statusText } from '../status';
import { teamCode } from '../team';
import type { Draft } from '../pageState';
import { useTimeline } from '../useTimeline';
import { Comments } from './Comments';
import { Icon } from './Icon';
import type { WatchVisible } from './MatchRow';
import { Monogram } from './Monogram';
import { ProbabilityLine } from './ProbabilityLine';
import { Score } from './Score';
import { TimelineChart } from './TimelineChart';

interface Props {
  match: Match;
  /** The latest prediction, undefined until it is loaded. */
  prediction: Prediction | undefined;
  /** Covers the page, as on a phone. */
  isModal: boolean;
  onClose: () => void;
  /** Loads the prediction of an upcoming match, whose row may be off the screen. */
  onUpcomingVisible: WatchVisible;
  /** For the live comments. */
  live: LiveSession | undefined;
  /** The comment from before the login. */
  firstDraft: Draft | undefined;
  onDraft: (draft: Draft) => void;
  onSignIn: () => void;
}

/** The details of one match. Mount it with the match id as key, so it takes the focus again. */
export function MatchPanel({
  match,
  prediction,
  isModal,
  onClose,
  onUpcomingVisible,
  live,
  firstDraft,
  onDraft,
  onSignIn,
}: Props) {
  const panel = useRef<HTMLElement>(null);
  useEffect(() => panel.current?.focus({ preventScroll: true }), []);

  const upcoming = match.status === 'SCHEDULED';
  useEffect(
    () => (upcoming ? onUpcomingVisible(match.id) : undefined),
    [upcoming, onUpcomingVisible, match.id],
  );

  const timeline = useTimeline(match.id, prediction);
  const finished = match.status === 'FINISHED';
  // After the match, its prediction is only the result. What the model said before is interesting.
  const first = timeline.points?.[0];
  const kickoffForecast = first?.trigger === 'MATCH_STARTED' ? first : undefined;
  const forecast = finished ? kickoffForecast : prediction;
  const forecastMissing = finished && timeline.points !== undefined && !kickoffForecast;

  return (
    <aside
      ref={panel}
      className="panel"
      role="dialog"
      aria-modal={isModal || undefined}
      aria-label={`${match.home.name} against ${match.away.name}`}
      tabIndex={-1}
    >
      <header className="panel-head">
        <p>
          {match.league.name} <span>{match.league.country}</span>
        </p>
        <button type="button" className="icon-button" aria-label="Close details" onClick={onClose}>
          <Icon name="close" />
        </button>
      </header>

      <Scoreboard match={match} />

      {!forecastMissing && (
        <Section title={finished ? 'Win probability at kickoff' : 'Win probability'}>
          <WinProbability match={match} forecast={forecast} />
        </Section>
      )}
      <Section title="Home win probability" note={match.home.name}>
        <TimelineChart
          points={timeline.points}
          failed={timeline.failed}
          sport={match.sport}
          status={match.status}
        />
      </Section>
      <Section title="Comments">
        <Comments
          key={match.id}
          matchId={match.id}
          live={live}
          firstDraft={firstDraft}
          onDraft={onDraft}
          onSignIn={onSignIn}
        />
      </Section>
    </aside>
  );
}

function Section({ title, note, children }: { title: string; note?: string; children: ReactNode }) {
  return (
    <section className="panel-section">
      <h3>
        {title}
        {note && <span>{note}</span>}
      </h3>
      {children}
    </section>
  );
}

function Scoreboard({ match }: { match: Match }) {
  const { homeScore, awayScore, kickoff } = match;
  const winner = finishedWinner(match);
  const scoreClass = (side: 'home' | 'away') => (winner && winner !== side ? 'is-loser' : undefined);
  return (
    <div className="scoreboard">
      <PanelTeam team={match.home} />
      <div className="scoreboard-center">
        {homeScore !== null && awayScore !== null ? (
          <p className="big-score">
            <span className={scoreClass('home')}>
              <Score value={homeScore} />
            </span>
            <span className="big-score-dash">–</span>
            <span className={scoreClass('away')}>
              <Score value={awayScore} />
            </span>
          </p>
        ) : (
          <p className="big-score">
            <time dateTime={kickoff}>{formatTime(kickoff)}</time>
          </p>
        )}
        <p className={isInPlay(match) ? 'scoreboard-status is-live' : 'scoreboard-status'}>
          {isInPlay(match) && <span className="live-dot" role="img" aria-label="Live" />}
          {statusText(match)}
        </p>
      </div>
      <PanelTeam team={match.away} />
      <p className="scoreboard-date">
        {formatLongDate(new Date(kickoff))}
        {homeScore !== null && `, ${formatTime(kickoff)}`}
      </p>
    </div>
  );
}

function PanelTeam({ team }: { team: Team }) {
  return (
    <div className="panel-team">
      <Monogram name={team.name} />
      <span>{team.name}</span>
    </div>
  );
}

function WinProbability({ match, forecast }: { match: Match; forecast: Forecast | undefined }) {
  if (!forecast) {
    return <div className="skeleton forecast-skeleton" aria-hidden="true" />;
  }
  const parts = outcomePercents(forecast, match.sport);
  return (
    <>
      <div className="chances">
        {parts.map(({ outcome, label }) => (
          <p key={outcome} className={outcome}>
            <b>{label}</b>
            <span>{outcome === 'draw' ? 'Draw' : teamCode(match[outcome].name)}</span>
          </p>
        ))}
      </div>
      <ProbabilityLine parts={parts} />
      <p className="expected">
        Expected final <b>{expectedFinal(forecast, match.sport)}</b>
      </p>
    </>
  );
}
