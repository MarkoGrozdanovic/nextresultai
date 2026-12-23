import { useEffect, useEffectEvent, useState } from 'react';
import type { Sport } from './api/matches';
import { Header } from './components/Header';
import { LiveSection } from './components/LiveSection';
import { ErrorState, LoadingState } from './components/States';
import { TodaySection } from './components/TodaySection';
import { groupByLeague } from './groupByLeague';
import { useSportCounts } from './useSportCounts';
import { useMatches } from './useMatches';
import { usePredictions } from './usePredictions';

export function App() {
  const [sport, setSport] = useState<Sport>();
  const { predictions, receive, refresh, watch } = usePredictions();
  const { data, failed, connection, loads } = useMatches(sport, receive);
  const counts = useSportCounts(sport, data?.today);

  const liveMatches = data?.live.flatMap((league) => league.matches);
  const liveCount = liveMatches?.length;
  const nextMatch = data?.today.find((match) => match.status === 'SCHEDULED');

  // The lists are loaded after every connect and every start of a match, and while polling. Each
  // time, the live predictions can have a gap too.
  const refreshPredictions = useEffectEvent(() =>
    refresh((liveMatches ?? []).map((match) => match.id)),
  );
  useEffect(() => {
    if (loads > 0) {
      refreshPredictions();
    }
  }, [loads]);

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
            <LiveSection leagues={data.live} nextMatch={nextMatch} predictions={predictions} />
            <TodaySection
              leagues={groupByLeague(data.today)}
              predictions={predictions}
              onUpcomingVisible={watch}
            />
          </>
        )}
      </main>
      <footer className="site-footer">
        Scores update live. Times are in your time zone.
      </footer>
    </>
  );
}
