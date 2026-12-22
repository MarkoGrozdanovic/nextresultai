/** A calm placeholder for a list without matches. */
export function EmptyState({ title, text }: { title: string; text: string }) {
  return (
    <div className="empty">
      <FloodlightIcon />
      <div>
        <p className="empty-title">{title}</p>
        <p className="empty-text">{text}</p>
      </div>
    </div>
  );
}

/** Grey shapes in the place of the cards and rows, while the first answer is on its way. */
export function LoadingState() {
  return (
    <>
      <p className="visually-hidden" role="status">
        Loading matches…
      </p>
      <div className="skeleton" aria-hidden="true">
        <div className="skeleton-bar title" />
        <div className="live-grid">
          {[1, 2, 3].map((key) => (
            <div key={key} className="skeleton-card" />
          ))}
        </div>
        <div className="skeleton-bar title" />
        {[1, 2, 3, 4, 5].map((key) => (
          <div key={key} className="skeleton-bar row" />
        ))}
      </div>
    </>
  );
}

/** The message when the matches could not be loaded. With older data, it is only a slim banner. */
export function ErrorState({ hasData }: { hasData: boolean }) {
  if (hasData) {
    return (
      <p className="banner" role="alert">
        Could not refresh the matches. You see older data.
      </p>
    );
  }
  return (
    <div className="empty is-error" role="alert">
      <FloodlightIcon />
      <div>
        <p className="empty-title">Could not load the matches.</p>
        <p className="empty-text">The page tries again automatically.</p>
      </div>
    </div>
  );
}

function FloodlightIcon() {
  return (
    <svg className="empty-icon" viewBox="0 0 48 48" aria-hidden="true">
      <path d="M24 46V22" />
      <path d="M17 46h14" />
      <rect x="12" y="6" width="24" height="14" rx="3" />
      <path d="M18 11h0M24 11h0M30 11h0M18 16h0M24 16h0M30 16h0" className="bulbs" />
    </svg>
  );
}
