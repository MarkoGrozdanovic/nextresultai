import { useState } from 'react';
import type { Sport } from './api/matches';
import { Header } from './components/Header';
import { LiveSection } from './components/LiveSection';
import { ErrorState, LoadingState } from './components/States';
import { TodaySection } from './components/TodaySection';
import { groupByLeague } from './groupByLeague';
import { useSportCounts } from './useSportCounts';
import { useMatches } from './useMatches';

export function App() {
  const [sport, setSport] = useState<Sport>();
  const { data, failed, connection } = useMatches(sport);
  const counts = useSportCounts(sport, data?.today);

  const liveCount = data?.live.reduce((sum, league) => sum + league.matches.length, 0);
  const nextMatch = data?.today.find((match) => match.status === 'SCHEDULED');

  return (
    <>
      <Header
        sport={sport}
        onSelectSport={setSport}
        counts={counts}
        liveCount={liveCount}
        connection={connection}
      />
      <main className="page">
        {failed && <ErrorState hasData={data !== undefined} />}
        {!data && !failed && <LoadingState />}
        {data && (
          <>
            <LiveSection leagues={data.live} nextMatch={nextMatch} />
            <TodaySection leagues={groupByLeague(data.today)} />
          </>
        )}
      </main>
      <footer className="site-footer">
        Scores update live. Times are in your time zone.
      </footer>
    </>
  );
}
