import { useEffect, useRef, type KeyboardEvent, type Ref } from 'react';
import type { Connection } from '../useLiveUpdates';
import { Icon } from './Icon';
import { Logo } from './Logo';
import { UserMenu } from './UserMenu';

interface Props {
  query: string;
  onSearch: (query: string) => void;
  connection: Connection;
  /** Undefined when the sidebar is always visible. */
  onOpenMenu: (() => void) | undefined;
  menuButton: Ref<HTMLButtonElement>;
  onSignIn: () => void;
  inert: boolean;
}

const CONNECTION_LABELS: Record<Connection, string> = {
  connecting: 'Connecting…',
  connected: 'Connected',
  reconnecting: 'Reconnecting…',
};

export function TopBar({
  query,
  onSearch,
  connection,
  onOpenMenu,
  menuButton,
  onSignIn,
  inert,
}: Props) {
  return (
    <header className="top-bar" inert={inert}>
      {onOpenMenu && (
        <button
          ref={menuButton}
          type="button"
          className="icon-button"
          aria-label="Open menu"
          aria-haspopup="dialog"
          onClick={onOpenMenu}
        >
          <Icon name="menu" />
        </button>
      )}
      <a className="brand" href="/" aria-label="NextResultAI, home">
        <Logo />
        <span className="wordmark" aria-hidden="true">
          NextResult<span>AI</span>
        </span>
      </a>
      <SearchField query={query} onSearch={onSearch} />
      {/* Focusable, so that keyboard and touch users can open the tooltip too. */}
      <div className={`connection is-${connection}`} role="status" tabIndex={0}>
        <span className="connection-dot" aria-hidden="true" />
        <span className="tooltip">{CONNECTION_LABELS[connection]}</span>
      </div>
      <UserMenu onSignIn={onSignIn} />
    </header>
  );
}

function SearchField({ query, onSearch }: Pick<Props, 'query' | 'onSearch'>) {
  const input = useRef<HTMLInputElement>(null);

  // The slash key jumps to the search, unless the visitor is typing already.
  useEffect(() => {
    const focusSearch = (event: globalThis.KeyboardEvent) => {
      const isTyping = document.activeElement?.matches('input, textarea');
      if (event.key === '/' && !isTyping) {
        event.preventDefault();
        input.current?.focus();
      }
    };
    document.addEventListener('keydown', focusSearch);
    return () => document.removeEventListener('keydown', focusSearch);
  }, []);

  const clearOnEscape = (event: KeyboardEvent) => {
    if (event.key === 'Escape' && query !== '') {
      // The page would close the detail panel with the same key.
      event.preventDefault();
      onSearch('');
    }
  };

  return (
    <div className="search" role="search">
      <Icon name="search" />
      <input
        ref={input}
        type="text"
        inputMode="search"
        enterKeyHint="search"
        autoComplete="off"
        spellCheck={false}
        placeholder="Team or league"
        aria-label="Search teams and leagues"
        value={query}
        onChange={(event) => onSearch(event.target.value)}
        onKeyDown={clearOnEscape}
      />
      {query === '' ? (
        <kbd aria-hidden="true">/</kbd>
      ) : (
        <button
          type="button"
          className="icon-button"
          aria-label="Clear search"
          onClick={() => {
            onSearch('');
            input.current?.focus();
          }}
        >
          <Icon name="close" />
        </button>
      )}
    </div>
  );
}
