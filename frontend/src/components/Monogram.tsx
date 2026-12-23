import type { CSSProperties } from 'react';
import { teamCode, teamColor } from '../team';

/** A quiet badge with the team code and a dot in the team color. Real crests are not used. */
export function Monogram({ name }: { name: string }) {
  const style = { '--team-color': teamColor(name) } as CSSProperties;
  return (
    <span className="monogram" style={style} aria-hidden="true">
      {teamCode(name)}
    </span>
  );
}
