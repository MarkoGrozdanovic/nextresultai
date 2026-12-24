/** Words that many club names share, so they make bad initials ("FC Barcelona" is "BA", not "FB"). */
const FILLER_WORDS = new Set(['fc', 'afc', 'cf', 'sc', 'ac', 'bc', 'fk', 'sk', 'the', 'de', 'of']);

/**
 * Codes that fans know, mostly where the rule in `teamCode` gives another one ("MAC" for Manchester
 * City). The keys are lowercase, without filler words and hyphens, so
 * AC Milan is "milan".
 */
const KNOWN_CODES = new Map([
  ['manchester united', 'MUN'],
  ['manchester city', 'MCI'],
  ['tottenham hotspur', 'TOT'],
  ['newcastle united', 'NEW'],
  ['liverpool', 'LIV'],
  ['barcelona', 'BAR'],
  ['real madrid', 'RMA'],
  ['real betis', 'RBE'],
  ['paris saint germain', 'PSG'],
  ['aston villa', 'AVL'],
  ['west ham united', 'WHU'],
  ['real sociedad', 'RSO'],
  ['atletico madrid', 'ATM'],
  ['bayer leverkusen', 'B04'],
  ['bayern munich', 'FCB'],
  ['borussia dortmund', 'BVB'],
  ['inter', 'INT'],
  ['milan', 'ACM'],
  ['crvena zvezda', 'CZV'],
  ['partizan', 'PAR'],
]);

/**
 * Three letters for monograms and places without room for the name. A known code wins. Otherwise "Arsenal" is
 * "ARS", "Boston Celtics" is "BOC" and "Los Angeles Lakers" is "LAL".
 */
export function teamCode(name: string): string {
  const words = meaningfulWords(name);
  const known = KNOWN_CODES.get(words.join(' ').toLowerCase());
  if (known) {
    return known;
  }
  const lettersPerWord = words.length > 2 ? [1, 1, 1] : words.length === 2 ? [2, 1] : [3];
  const code = lettersPerWord.map((count, i) => [...(words[i] ?? '')].slice(0, count).join(''));
  return code.join('').toUpperCase() || '?';
}

/** The words of the name without the filler words, unless it has only those. */
function meaningfulWords(name: string): string[] {
  const words = name.split(/[\s-]+/).filter((word) => /\p{L}/u.test(word));
  const meaningful = words.filter((word) => !FILLER_WORDS.has(word.toLowerCase()));
  return meaningful.length > 0 ? meaningful : words;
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
 * The color of the small dot on the team's monogram. OKLCH keeps the lightness the same for every
 * hue, so no team shines brighter than another.
 */
export function teamColor(name: string): string {
  return `oklch(0.7 0.13 ${teamHue(name)})`;
}
