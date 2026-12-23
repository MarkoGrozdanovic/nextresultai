/** The logo mark: a "next" chevron that points at a result. It is our own drawing. */
export function Logo() {
  return (
    <svg className="logo" viewBox="0 0 24 24" aria-hidden="true">
      <path d="m5 5 7 7-7 7" className="logo-chevron" />
      <circle cx="17.5" cy="12" r="2.5" className="logo-point" />
    </svg>
  );
}
