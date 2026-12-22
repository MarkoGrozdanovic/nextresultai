/** Words that many club names share, so they make bad initials ("FC Barcelona" is "BA", not "FB"). */
const FILLER_WORDS = new Set(['fc', 'afc', 'cf', 'sc', 'ac', 'bc', 'fk', 'sk', 'the', 'de', 'of']);

/** Two letters for a team monogram: the first letters of two words, or the start of one word. */
export function initials(name: string): string {
  const words = name.split(/[\s-]+/).filter((word) => /\p{L}/u.test(word));
  const meaningful = words.filter((word) => !FILLER_WORDS.has(word.toLowerCase()));
  const chosen = meaningful.length > 0 ? meaningful : words;
  const [first = '', second] = chosen;
  const letters = second ? firstLetter(first) + firstLetter(second) : [...first].slice(0, 2).join('');
  return letters.toUpperCase() || '?';
}

/** The first letter, also when it is outside the Basic Multilingual Plane. */
function firstLetter(word: string): string {
  return [...word][0] ?? '';
}

/**
 * A hue from 0 to 359 for the team name. The same name always gets the same hue, so a team keeps
 * its color between refreshes and pages. It is a FNV-1a hash, which spreads similar names well.
 */
export function teamHue(name: string): number {
  let hash = 0x811c9dc5;
  for (const char of name.trim().toLowerCase()) {
    hash ^= char.codePointAt(0) ?? 0;
    hash = Math.imul(hash, 0x01000193);
  }
  return (hash >>> 0) % 360;
}

/**
 * The monogram background for the team. OKLCH keeps the lightness the same for every hue, so white
 * initials have the same contrast (about 7:1) on a yellow team as on a blue one.
 */
export function teamColor(name: string): string {
  return `oklch(0.46 0.13 ${teamHue(name)})`;
}
