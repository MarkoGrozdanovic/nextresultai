import type { LeagueMatches } from '../api/matches';
import { LeagueGroup } from './LeagueGroup';
import { EmptyState } from './States';

const dayFormat = new Intl.DateTimeFormat('en-GB', { weekday: 'long', day: 'numeric', month: 'long' });

/** The timeline of today, one group per league. */
export function TodaySection({ leagues }: { leagues: LeagueMatches[] }) {
  return (
    <section className="section" aria-labelledby="today-title">
      <div className="section-head">
        <h2 id="today-title">Today</h2>
        <span className="section-date">{dayFormat.format(new Date())}</span>
      </div>
      {leagues.length === 0 ? (
        <EmptyState title="There are no matches today." text="A quiet day. Come back tomorrow." />
      ) : (
        <div className="today-leagues">
          {leagues.map(({ league, matches }) => (
            <LeagueGroup key={league.id} league={league} matches={matches} />
          ))}
        </div>
      )}
    </section>
  );
}
