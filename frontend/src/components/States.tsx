interface EmptyProps {
  title: string;
  text: string;
  action?: { label: string; onClick: () => void } | undefined;
}

/** A calm placeholder for a list without matches. */
export function EmptyState({ title, text, action }: EmptyProps) {
  return (
    <div className="empty">
      <p className="empty-title">{title}</p>
      <p>{text}</p>
      {action && (
        <button type="button" className="text-button" onClick={action.onClick}>
          {action.label}
        </button>
      )}
    </div>
  );
}

/** Grey shapes in the place of the rows, while the first answer is on its way. */
export function LoadingState() {
  return (
    <>
      <p className="visually-hidden" role="status">
        Loading matches…
      </p>
      <div className="skeleton-list" aria-hidden="true">
        {[1, 2, 3, 4, 5, 6].map((key) => (
          <div key={key} className="skeleton-row">
            <span className="skeleton" />
            <span className="skeleton" />
            <span className="skeleton" />
          </div>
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
    <div className="empty" role="alert">
      <p className="empty-title">Could not load the matches.</p>
      <p>The page tries again automatically.</p>
    </div>
  );
}
