import { expect, test } from 'vitest';
import stylesheet from './index.css?raw';

// jsdom does not apply CSS, so these tests read the stylesheet as text.

test('reads the real stylesheet, not an empty placeholder', () => {
  expect(stylesheet).toContain('--live:');
});

test('has only the dark theme, whatever the visitor prefers', () => {
  expect(stylesheet).not.toContain('prefers-color-scheme');
});

test('tells the browser to draw its controls and scrollbars dark', () => {
  expect(stylesheet).toMatch(/:root\s*\{[^}]*color-scheme:\s*dark;/);
});
