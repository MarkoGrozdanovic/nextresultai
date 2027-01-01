import type { Day } from './day';
import type { View } from './listing';

/** A comment that is not posted yet. */
export interface Draft {
  matchId: string;
  text: string;
}

/** What the visitor sees. It survives the way to the login page and back, so it must be plain JSON. */
export interface PageState {
  day: Day;
  view: View;
  query: string;
  /** The match in the detail panel. */
  selectedId?: string | undefined;
  draft?: Draft | undefined;
}
