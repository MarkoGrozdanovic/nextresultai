/* global console, document, process */
/**
 * Checks that the page never scrolls sideways on phones. It opens the running dev server at the
 * phone widths with the list, the drawer and the detail panel, and fails if the page or any element
 * is wider than the screen.
 *
 * Usage: npm run dev (in another terminal), then npm run check:overflow [url]
 * Needs a browser once: npx playwright install chromium
 */
import { chromium } from 'playwright';

const url = process.argv[2] ?? 'http://localhost:5173/';
const widths = [320, 375, 393, 430];

const browser = await chromium.launch();
let failed = false;
try {
  for (const width of widths) {
    const page = await browser.newPage({ viewport: { width, height: 800 } });
    await page.goto(url, { waitUntil: 'domcontentloaded' });
    await page.locator('.match-button').first().waitFor();
    // Until then, a hidden frame of the login is outside the screen.
    await page.locator('.user-button:not(.is-checking)').waitFor();
    await check(page, width, 'list');
    await page.getByRole('button', { name: 'Open menu' }).click();
    await check(page, width, 'drawer');
    await page.keyboard.press('Escape');
    await page.locator('.match-button').first().click();
    await check(page, width, 'panel');
    await page.close();
  }
} finally {
  await browser.close();
}
process.exitCode = failed ? 1 : 0;

async function check(page, width, view) {
  // The drawer and the panel slide in.
  await page.waitForTimeout(300);
  const result = await page.evaluate(() => {
    const root = document.documentElement;
    const tooWide = [...document.querySelectorAll('body *')]
      .filter((element) => {
        const box = element.getBoundingClientRect();
        return box.width > 0 && (box.right > root.clientWidth + 0.5 || box.left < -0.5);
      })
      .slice(0, 5)
      .map((element) => `${element.tagName.toLowerCase()}.${element.className}`);
    return { scrollWidth: root.scrollWidth, clientWidth: root.clientWidth, tooWide };
  });
  const ok = result.scrollWidth === result.clientWidth && result.tooWide.length === 0;
  failed ||= !ok;
  console.log(
    `${ok ? 'ok  ' : 'FAIL'} ${width}px ${view}: scrollWidth ${result.scrollWidth}, ` +
      `clientWidth ${result.clientWidth}${ok ? '' : `, too wide: ${result.tooWide.join(', ')}`}`,
  );
}
