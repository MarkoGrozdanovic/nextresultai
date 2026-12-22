import type { CSSProperties } from 'react';
import { initials, teamColor } from '../team';

/** A round badge with the team initials. Real crests are not used, so every team gets one of these. */
export function Monogram({ name }: { name: string }) {
  const style = { '--team-color': teamColor(name) } as CSSProperties;
  return (
    <span className="monogram" style={style} aria-hidden="true">
      {initials(name)}
    </span>
  );
}
