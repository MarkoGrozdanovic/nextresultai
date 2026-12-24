import { expect, test } from 'vitest';
import stylesheet from './index.css?raw';

// jsdom does not apply CSS, so these tests read the stylesheet as text.

test('reads the real stylesheet, not an empty placeholder', () => {
  expect(stylesheet).toContain('--accent:');
});

test('has only the dark theme, whatever the visitor prefers', () => {
  expect(stylesheet).not.toContain('prefers-color-scheme');
});

test('tells the browser to draw its controls and scrollbars dark', () => {
  expect(stylesheet).toMatch(/:root\s*\{[^}]*color-scheme:\s*dark;/);
});

/** The relative luminance of WCAG for a color that the stylesheet declares as #rrggbb. */
function luminance(variable: string): number {
  const hex = stylesheet.match(new RegExp(`${variable}: #([0-9a-f]{6});`))?.[1];
  if (!hex) {
    throw new Error(`${variable} is not declared as #rrggbb`);
  }
  const [r = 0, g = 0, b = 0] = [0, 2, 4].map((start) => {
    const channel = parseInt(hex.slice(start, start + 2), 16) / 255;
    return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

test.each([
  ['--text', '--bg'],
  ['--text', '--surface-2'],
  ['--text-2', '--bg'],
  ['--text-2', '--surface'],
  ['--text-2', '--surface-2'],
  ['--accent', '--bg'],
  ['--accent', '--surface'],
])('%s on %s has the AA contrast of 4.5', (text, background) => {
  const contrast = (luminance(text) + 0.05) / (luminance(background) + 0.05);
  expect(contrast).toBeGreaterThanOrEqual(4.5);
});
