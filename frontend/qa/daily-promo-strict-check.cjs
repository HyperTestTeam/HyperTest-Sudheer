const assert = require('node:assert/strict');
const { chromium } = require('playwright-core');
const { browserExecutable } = require('./support/runtime.cjs');
(async () => {
  const browser = await chromium.launch({ headless: true, executablePath: browserExecutable() });
  try {
    const context = await browser.newContext({ reducedMotion: 'reduce' });
    await context.addInitScript(async () => {
      const hash = await crypto.subtle.digest('SHA-256', new TextEncoder().encode('QA-STRICT'));
      localStorage.setItem('zaylope-affiliate-intro-v2:' + Array.from(new Uint8Array(hash), b => b.toString(16).padStart(2, '0')).join(''), 'done');
    });
    const page = await context.newPage();
    let owner = 'QA-STRICT';
    let claims = 0; let authorizations = 0; let impressions = 0;
    await page.route('**/api/v1/**', route => {
      const url = route.request().url();
      let data;
      if (url.endsWith('/claim')) { claims++; data = { eligible: true, token: '00000000-0000-0000-0000-000000000000', day: '2026-11-28' }; }
      else if (url.endsWith('/authorize')) { authorizations++; data = { authorized: true, remainingDayMs: 3600000 }; }
      else if (url.endsWith('/displayed')) { impressions++; return route.fulfill({ status: 204, body: '' }); }
      else data = url.endsWith('/session') ? { authenticated: true, canAccessDashboard: true, eligibleStep: 'DASHBOARD' } : { membershipStatus: 'ACTIVE', affiliateId: owner, applicantName: 'QA Member' };
      return route.fulfill({ json: data });
    });
    const origin = process.env.ZAYLOPE_STRICT_ORIGIN || 'http://127.0.0.1:5180';
    await page.goto(origin + '/affiliate');
    await page.locator('.af-promotion-carousel').waitFor();
    await page.goto(origin + '/affiliate/learning');
    await page.waitForTimeout(1700); assert.equal(claims, 0);
    await page.goto(origin + '/affiliate');
    await page.locator('.af-daily-dialog[open]').waitFor(); await page.waitForTimeout(100);
    assert.equal(claims, 1); assert.equal(authorizations, 1); assert.equal(impressions, 1);
    await page.getByRole('button', { name: 'Close dialog' }).click();
    await page.locator('.af-daily-dialog').waitFor({ state: 'detached' });
    assert.equal(await page.evaluate(() => document.body.style.overflow), '');
    console.log('PASS development React StrictMode: route cancellation, one claim/authorization/impression, close cleanup');
    owner = 'QA-STRICT-SECOND';
    await page.evaluate(() => window.dispatchEvent(new Event('focus')));
    await page.locator('.af-onboarding[open]').waitFor();
    await page.getByRole('button', { name: 'Skip for now' }).click();
    await page.locator('.af-daily-dialog[open]').waitFor(); await page.waitForTimeout(100);
    assert.equal(claims, 2); assert.equal(authorizations, 2); assert.equal(impressions, 2);
    await page.setViewportSize({ width: 320, height: 568 });
    await page.locator('.af-daily-dialog').evaluate(dialog => { dialog.scrollTop = dialog.scrollHeight; });
    const bounds = await page.locator('.af-daily-dialog .af-close').boundingBox();
    assert.ok(bounds.y >= 0 && bounds.y + bounds.height <= 568);
    await page.getByRole('button', { name: 'Close dialog' }).click();
    console.log('PASS live session account change has independent eligibility; close remains visible at 320x568 after scrolling');
  } finally { await browser.close(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
