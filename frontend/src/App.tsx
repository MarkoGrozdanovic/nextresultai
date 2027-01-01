import { useDeferredValue, useEffect, useEffectEvent, useMemo, useRef, useState } from 'react';
import { signIn, useAuth } from './auth';
import { catalogueOf } from './catalogue';
import { DayStrip } from './components/DayStrip';
import { MatchList } from './components/MatchList';
import { MatchPanel } from './components/MatchPanel';
import { rowId } from './components/MatchRow';
import { Sidebar } from './components/Sidebar';
import { EmptyState, ErrorState, LoadingState } from './components/States';
import { TopBar } from './components/TopBar';
import { dateOf, type Day } from './day';
import { formatLongDate, formatTime } from './format';
import { listing, liveMatches, matchesOf, viewTitle, type View } from './listing';
import type { Draft, PageState } from './pageState';
import { useMatches } from './useMatches';
import { DRAWER, FULL_SCREEN_PANEL, useMediaQuery } from './useMediaQuery';
import { usePredictions } from './usePredictions';

const ALL: View = { kind: 'all' };

/** @param initial what the visitor saw before the login, undefined for a new visit */
export function App({ initial }: { initial?: PageState | undefined }) {
  const [day, setDay] = useState<Day>(initial?.day ?? 'today');
  const [view, setView] = useState<View>(initial?.view ?? ALL);
  const [query, setQuery] = useState(initial?.query ?? '');
  const [selectedId, setSelectedId] = useState(initial?.selectedId);
  const [menuOpen, setMenuOpen] = useState(false);
  // The comment form has its text itself. Here it is only kept for the way to the login page, in a ref,
  // because a day can have thousands of rows that must not render again for every key.
  const draft = useRef(initial?.draft);
  const [firstDraft, setFirstDraft] = useState(initial?.draft);
  const menuButton = useRef<HTMLButtonElement>(null);
  const hasDrawer = useMediaQuery(DRAWER);
  const hasFullScreenPanel = useMediaQuery(FULL_SCREEN_PANEL);

  const { problem } = useAuth();
  const { predictions, receive, refresh, watch } = usePredictions();
  const { data, lastData, failed, connection, session, loads } = useMatches(day, receive);

  // The lists are loaded after every connect and every start of a match, and while polling. Each
  // time, the live predictions can have a gap too.
  const refreshPredictions = useEffectEvent(() =>
    refresh(data ? liveMatches(data).map((match) => match.id) : []),
  );
  useEffect(() => {
    if (loads > 0) {
      refreshPredictions();
    }
  }, [loads]);

  // A day can have thousands of matches, so they are not filtered again for every new prediction.
  const matches = useMemo(() => data && matchesOf(data, day), [data, day]);
  const catalogue = useMemo(
    () => lastData && catalogueOf(matchesOf(lastData, day), liveMatches(lastData)),
    [lastData, day],
  );
  // Typing stays fluent while the list follows.
  const search = useDeferredValue(query);
  const shown = useMemo(() => matches && listing(matches, view, search), [matches, view, search]);
  const selected = matches?.find((match) => match.id === selectedId);

  const drawerOpen = hasDrawer && menuOpen;
  const panelIsModal = hasFullScreenPanel && selected !== undefined;

  const closeMenu = () => {
    setMenuOpen(false);
    menuButton.current?.focus();
  };
  const closePanel = () => {
    setSelectedId(undefined);
    if (selected) {
      document.getElementById(rowId(selected.id))?.focus();
    }
  };
  const selectDay = (next: Day) => {
    setDay(next);
    setSelectedId(undefined);
  };
  const selectView = (next: View) => {
    setView(next);
    if (next.kind === 'live') {
      // Live is always now.
      selectDay('today');
    }
    if (drawerOpen) {
      closeMenu();
    }
    window.scrollTo(0, 0);
  };

  const keepDraft = (next: Draft) => {
    draft.current = next;
    setFirstDraft(undefined);
  };
  const signInHere = () =>
    void signIn({ day, view, query, selectedId, draft: draft.current });

  const closeTopmost = useEffectEvent((event: KeyboardEvent) => {
    if (event.key !== 'Escape' || event.defaultPrevented) {
      return;
    }
    if (drawerOpen) {
      closeMenu();
    } else {
      closePanel();
    }
  });
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => closeTopmost(event);
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, []);

  // The page behind the drawer or a full-screen panel must not scroll.
  const covered = drawerOpen || panelIsModal;
  useEffect(() => {
    document.documentElement.classList.toggle('is-covered', covered);
  }, [covered]);

  const isEmpty = shown?.pinned.length === 0 && shown.leagues.length === 0;
  const nextMatch = matches?.find((match) => match.status === 'SCHEDULED');
  return (
    <div className={selected ? 'app has-panel' : 'app'}>
      <TopBar
        query={query}
        onSearch={setQuery}
        connection={connection}
        onOpenMenu={hasDrawer ? () => setMenuOpen(true) : undefined}
        menuButton={menuButton}
        onSignIn={signInHere}
        inert={covered}
      />
      {(!hasDrawer || drawerOpen) && (
        <Sidebar
          catalogue={catalogue}
          view={view}
          onSelect={selectView}
          onClose={hasDrawer ? closeMenu : undefined}
          inert={panelIsModal}
        />
      )}
      <main className="main" inert={covered}>
        <header className="page-head">
          <div>
            <h1>{viewTitle(view)}</h1>
            <p>{formatLongDate(dateOf(day))}</p>
          </div>
          {view.kind !== 'live' && <DayStrip selected={day} onSelect={selectDay} />}
        </header>
        {problem && (
          <p className="banner" role="alert">
            {problem}
          </p>
        )}
        {failed && <ErrorState hasData={data !== undefined} />}
        {!data && !failed && <LoadingState />}
        {shown && !isEmpty && (
          <MatchList
            // Another view starts with its own expanded leagues.
            key={`${day} ${viewTitle(view)}`}
            listing={shown}
            predictions={predictions}
            selectedId={selectedId}
            onSelect={setSelectedId}
            onUpcomingVisible={watch}
          />
        )}
        {isEmpty &&
          (search.trim() !== '' ? (
            <EmptyState
              title={`Nothing found for “${search.trim()}”`}
              text={
                view.kind === 'all'
                  ? 'Try the name of a team, a league or a country.'
                  : `Only ${viewTitle(view)} was searched.`
              }
              action={
                view.kind === 'all'
                  ? { label: 'Clear search', onClick: () => setQuery('') }
                  : { label: 'Search all matches', onClick: () => selectView(ALL) }
              }
            />
          ) : view.kind === 'live' ? (
            <EmptyState
              title="No matches are live right now"
              text={
                nextMatch
                  ? `Next kickoff ${formatTime(nextMatch.kickoff)}: ${nextMatch.home.name} against ${nextMatch.away.name}.`
                  : 'No more matches are planned for today.'
              }
              action={{ label: 'Show all matches', onClick: () => selectView(ALL) }}
            />
          ) : (
            <EmptyState
              title="No matches on this day"
              text={
                day === 'tomorrow'
                  ? 'The fixtures are not published yet.'
                  : 'Nothing was played here.'
              }
              action={
                view.kind === 'all'
                  ? undefined
                  : { label: 'Show all matches', onClick: () => selectView(ALL) }
              }
            />
          ))}
      </main>
      {selected && (
        <MatchPanel
          key={selected.id}
          match={selected}
          prediction={predictions.get(selected.id)}
          isModal={panelIsModal}
          onClose={closePanel}
          onUpcomingVisible={watch}
          live={session}
          firstDraft={firstDraft}
          onDraft={keepDraft}
          onSignIn={signInHere}
        />
      )}
    </div>
  );
}
