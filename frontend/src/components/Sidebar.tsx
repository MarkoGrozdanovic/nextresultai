import { useEffect, useRef, type ReactNode } from 'react';
import { moveFocusWithArrows } from '../arrowKeys';
import type { Catalogue } from '../catalogue';
import { formatCount } from '../format';
import { sameView, viewTitle, type View } from '../listing';
import { Icon } from './Icon';
import { SportIcon } from './SportIcon';

interface Props {
  /** Undefined before the first answer. */
  catalogue: Catalogue | undefined;
  view: View;
  onSelect: (view: View) => void;
  /** Set when the sidebar is a drawer over the page. */
  onClose: (() => void) | undefined;
  inert: boolean;
}

/** Filters the list by sport, live matches or league. */
export function Sidebar({ catalogue, view, onSelect, onClose, inert }: Props) {
  const nav = useRef<HTMLElement>(null);
  const isDrawer = onClose !== undefined;
  useEffect(() => {
    if (isDrawer) {
      nav.current?.querySelector('button')?.focus();
    }
  }, [isDrawer]);

  const entry = (target: View, count: number | undefined, icon?: ReactNode, isLive = false) => (
    <Entry
      label={viewTitle(target)}
      count={count}
      icon={icon}
      isLive={isLive}
      selected={sameView(target, view)}
      onClick={() => onSelect(target)}
    />
  );
  return (
    <>
      {onClose && <div className="backdrop" onClick={onClose} />}
      <nav
        ref={nav}
        className={isDrawer ? 'sidebar is-drawer' : 'sidebar'}
        aria-label="Filter matches"
        {...(isDrawer ? { role: 'dialog', 'aria-modal': true } : {})}
        inert={inert}
        onKeyDown={moveFocusWithArrows}
      >
        {onClose && (
          <button type="button" className="icon-button" aria-label="Close menu" onClick={onClose}>
            <Icon name="close" />
          </button>
        )}
        <ul>
          <li>
            {entry(
              { kind: 'live' },
              catalogue?.live,
              <span className="live-dot" aria-hidden="true" />,
            )}
          </li>
        </ul>
        <h2>Sports</h2>
        <ul>
          <li>{entry({ kind: 'all' }, catalogue?.all, <Icon name="grid" />)}</li>
          {(['FOOTBALL', 'BASKETBALL'] as const).map((sport) => (
            <li key={sport}>
              {entry(
                { kind: 'sport', sport },
                catalogue?.sports[sport],
                <SportIcon sport={sport} decorative />,
              )}
            </li>
          ))}
        </ul>
        {catalogue?.countries.map(({ country, leagues }) => (
          <section key={country} aria-label={country}>
            <h2>{country}</h2>
            <ul>
              {leagues.map(({ league, sport, count, isLive }) => (
                <li key={league.id}>
                  {entry({ kind: 'league', league }, count, <SportIcon sport={sport} />, isLive)}
                </li>
              ))}
            </ul>
          </section>
        ))}
      </nav>
    </>
  );
}

interface EntryProps {
  label: string;
  count: number | undefined;
  icon: ReactNode;
  isLive: boolean;
  selected: boolean;
  onClick: () => void;
}

function Entry({ label, count, icon, isLive, selected, onClick }: EntryProps) {
  return (
    <button
      type="button"
      className="entry"
      aria-current={selected ? 'true' : undefined}
      onClick={onClick}
    >
      {icon}
      <span className="entry-label">{label}</span>
      {isLive && <span className="live-dot" role="img" aria-label="Live now" />}
      {count !== undefined && (
        <span className="count">
          {formatCount(count)}
          <span className="visually-hidden"> matches</span>
        </span>
      )}
    </button>
  );
}
