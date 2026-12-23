import { vi } from 'vitest';

/** Stands in for matchMedia, which jsdom does not have. Only the given queries match. */
export function stubMatchMedia(...matching: string[]) {
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: matching.includes(query),
    addEventListener: () => undefined,
    removeEventListener: () => undefined,
  }));
}
