/**
 * A pulsing green dot. It has a label, because color and motion alone mean nothing to a screen
 * reader. Next to text that already says "live", it is decorative and hidden instead.
 */
export function LiveDot({ decorative = false }: { decorative?: boolean }) {
  return decorative ? (
    <span className="live-dot" aria-hidden="true" />
  ) : (
    <span className="live-dot" role="img" aria-label="Live" />
  );
}
