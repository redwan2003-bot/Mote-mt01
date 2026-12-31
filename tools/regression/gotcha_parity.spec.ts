import { test, expect } from '@playwright/test';

const VIEWPORTS = [
  { width: 1440, height: 900 },
  { width: 1280, height: 720 },
  { width: 390, height: 844 },
];

for (const vp of VIEWPORTS) {
  test(`MOTE MT-01 gotcha.earth parity at ${vp.width}x${vp.height}`, async ({ page }) => {
    await page.setViewportSize(vp);
    const errors: string[] = [];
    page.on('console', (m) => { if (m.type() === 'error') errors.push(m.text()); });

    await page.goto('http://127.0.0.1:8767/landing.html', { waitUntil: 'networkidle' });
    expect(errors).toEqual([]);

    // 0 unlabeled buttons
    const unlabeled = await page.evaluate(() =>
      Array.from(document.querySelectorAll('button')).filter(
        (b) => !b.getAttribute('aria-label') && !b.textContent?.trim()
      ).length
    );
    expect(unlabeled).toBe(0);

    // Reachable SCROLL DOWN button
    const hsTabIndex = await page.locator('#hsBtn').getAttribute('tabindex');
    expect(hsTabIndex).toBe('0');

    // Unlocked PLATE timeline
    await page.locator('.plate-btn').nth(2).click();
    await expect(page.locator('#sceneSg')).toHaveClass(/is-active/);

    // Audio mute toggle
    await page.locator('#sfxMuteBtn').click();
    await expect(page.locator('#sfxMuteBtn')).toHaveAttribute('aria-pressed', 'true');
  });
}
