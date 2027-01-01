import { useEffect, useRef, useState, type KeyboardEvent } from 'react';
import { ACCOUNT_URL, signOut, useAuth } from '../auth';
import { Icon } from './Icon';

/** The button "Sign in", or the name of the user with a small menu. */
export function UserMenu({ onSignIn }: { onSignIn: () => void }) {
  const { checking, user } = useAuth();
  const [open, setOpen] = useState(false);
  const root = useRef<HTMLDivElement>(null);
  const button = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (!open) {
      return;
    }
    const closeOutside = (event: Event) => {
      if (!root.current?.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    // A click, or the Tab key out of the menu.
    document.addEventListener('pointerdown', closeOutside);
    document.addEventListener('focusin', closeOutside);
    return () => {
      document.removeEventListener('pointerdown', closeOutside);
      document.removeEventListener('focusin', closeOutside);
    };
  }, [open]);

  const closeOnEscape = (event: KeyboardEvent) => {
    if (event.key === 'Escape' && open) {
      // The page would close the detail panel with the same key.
      event.preventDefault();
      setOpen(false);
      button.current?.focus();
    }
  };

  if (!user) {
    return (
      <button
        type="button"
        // Takes its space at once, so that the search does not move when the answer arrives.
        className={checking ? 'user-button is-checking' : 'user-button'}
        disabled={checking}
        onClick={onSignIn}
      >
        <Icon name="user" />
        <span className="user-label">Sign in</span>
      </button>
    );
  }
  return (
    <div ref={root} className="user" onKeyDown={closeOnEscape}>
      <button
        ref={button}
        type="button"
        className="user-button"
        aria-expanded={open}
        onClick={() => setOpen(!open)}
      >
        <Icon name="user" />
        <span className="user-label">{user.name}</span>
      </button>
      {open && (
        <div className="user-menu">
          <p>{user.name}</p>
          {/* A new tab, because the page would lose its state. */}
          <a href={ACCOUNT_URL} target="_blank" rel="noreferrer">
            Account
          </a>
          <button type="button" onClick={() => void signOut()}>
            Sign out
          </button>
        </div>
      )}
    </div>
  );
}
