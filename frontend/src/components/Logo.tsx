/**
 * The logo mark: the center circle and halfway line of a pitch, crossed by a "next" chevron, with a
 * small spark for the predictions. It is our own drawing, not the crest of a club or a league.
 */
export function Logo() {
  return (
    <svg className="logo" viewBox="0 0 32 32" aria-hidden="true">
      <rect x="1.5" y="1.5" width="29" height="29" rx="9" className="logo-tile" />
      <path d="M16 4v24" className="logo-line" />
      <circle cx="16" cy="16" r="6.5" className="logo-line" />
      <path d="m13 10.5 5.5 5.5-5.5 5.5" className="logo-chevron" />
      <path d="M24.5 5.5 25.3 7.7 27.5 8.5 25.3 9.3 24.5 11.5 23.7 9.3 21.5 8.5 23.7 7.7Z" className="logo-spark" />
    </svg>
  );
}
