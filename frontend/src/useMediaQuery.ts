import { useCallback, useSyncExternalStore } from 'react';

/** Below this width, the sidebar is a drawer. Keep it equal to the media queries in index.css. */
export const DRAWER = '(max-width: 63.99rem)';

/** Below this width, the detail panel fills the screen. Keep it equal to index.css too. */
export const FULL_SCREEN_PANEL = '(max-width: 47.99rem)';

/** Tells if the media query matches now, and renders again when that changes. */
export function useMediaQuery(query: string): boolean {
  const subscribe = useCallback(
    (onChange: () => void) => {
      const list = window.matchMedia(query);
      list.addEventListener('change', onChange);
      return () => list.removeEventListener('change', onChange);
    },
    [query],
  );
  return useSyncExternalStore(subscribe, () => window.matchMedia(query).matches);
}
