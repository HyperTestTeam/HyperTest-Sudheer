const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright-core');
const { browserExecutable } = require('./support/runtime.cjs');
const { serveProduction } = require('./support/production-fixture.cjs');
const output = path.resolve(__dirname, '../../docs/previews/daily-promotion/implemented');
const rows = new Map();
const results = [];
let day = '2026-11-28';
let fail = false;
let remainingDayMs = 3600000;
let claims = 0;
let displays = 0;
let browser;
const origin = 'http://localhost:5173';
const pass = name => { results.push(name); console.log('PASS ' + name); };
async function contextFor(owner, intro = true) {
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 }, reducedMotion: 'reduce' });
  let authenticated = true;
  if (intro) await context.addInitScript(async owner => {
    const hash = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(owner));
    localStorage.setItem('zaylope-affiliate-intro-v2:' + Array.from(new Uint8Array(hash), b => b.toString(16).padStart(2, '0')).join(''), 'done');
  }, owner);
  async function pageFor() {
    const page = await context.newPage();
    await serveProduction(page);
    await page.route('**/api/v1/**', async route => {
      const url = new URL(route.request().url());
      const suffix = url.pathname.split('/').pop();
      if (url.pathname.includes('/promotions/daily/')) {
        if (fail) return route.fulfill({ status: 503, json: { detail: 'Unavailable' } });
        const key = owner + ':' + day;
        const row = rows.get(key);
        if (suffix === 'claim') {
          claims++;
          if (row && (row.authorized || row.expires > Date.now())) return route.fulfill({ json: { eligible: false, day } });
          const token = require('node:crypto').randomUUID();
          rows.set(key, { token, expires: Date.now() + 30000 });
          return route.fulfill({ json: { eligible: true, day, token } });
        }
        const payload = route.request().postDataJSON();
        const valid = row && row.token === payload.token && payload.day === day;
        if (suffix === 'authorize') {
          if (valid) row.authorized = true;
          return route.fulfill({ json: { authorized: Boolean(valid), remainingDayMs } });
        }
        if (valid && row.authorized) { row.displayed = true; displays++; }
        return route.fulfill({ status: 204, body: '' });
      }
      if (suffix === 'logout') { authenticated = false; return route.fulfill({ json: {} }); }
      return route.fulfill({ json: suffix === 'session'
        ? { authenticated, canAccessDashboard: authenticated, eligibleStep: 'DASHBOARD', fullName: 'QA Member' }
        : { membershipStatus: 'ACTIVE', affiliateId: owner, applicantName: 'QA Member' } });
    });
    page.on('pageerror', error => { throw error; });
    return page;
  }
  return { context, pageFor, login: () => { authenticated = true; } };
}
async function open(page) { await page.goto(origin + '/affiliate'); await page.locator('.af-promotion-carousel').waitFor(); }
async function shown(page) { await page.locator('.af-daily-dialog[open]').waitFor({ timeout: 7000 }); }
async function absent(page) { await page.waitForTimeout(1900); assert.equal(await page.locator('.af-daily-dialog[open]').count(), 0); }
(async () => {
  fs.mkdirSync(output, { recursive: true });
  browser = await chromium.launch({ headless: true, executablePath: browserExecutable() });
  try {
    const a = await contextFor('QA-DAILY-A'); const p = await a.pageFor();
    await open(p); assert.equal(await p.locator('.af-daily-dialog[open]').count(), 0);
    await p.locator('#affiliate-main').focus();
    await p.waitForTimeout(700); assert.equal(await p.locator('.af-daily-dialog[open]').count(), 0);
    await shown(p); await p.waitForTimeout(100);
    assert.equal(claims, 1); assert.equal(displays, 1);
    assert.equal(await p.evaluate(() => document.body.style.overflow), 'hidden');
    pass('First daily dashboard visit: delayed display and immediate impression acknowledgement');
    const heights = [];
    for (const width of [1440, 768, 390, 320]) {
      await p.setViewportSize({ width, height: width <= 390 ? 844 : 900 });
      for (let slide = 0; slide < 3; slide++) {
        await p.locator('.af-daily-dialog .af-promotion-dots button').nth(slide).click();
        await p.screenshot({ path: path.join(output, `${width}-slide-${slide + 1}.png`) });
        const bounds = await p.locator('.af-daily-dialog').boundingBox();
        assert.ok(bounds.x >= 0 && bounds.x + bounds.width <= width + 1);
        assert.ok(bounds.width <= 760);
        const targets = await p.locator('.af-daily-dialog button,.af-daily-dialog a').evaluateAll(elements => elements.map(e => { const r = e.getBoundingClientRect(); return [r.width, r.height]; }));
        assert.ok(targets.every(([w,h]) => w >= 43.9 && h >= 43.9), JSON.stringify(targets));
        heights.push({ width, slide, height: bounds.height });
      }
    }
    pass('All three slides at desktop/tablet/mobile/320px: screenshot captures, bounds and 44px controls');
    await p.locator('.af-daily-dialog .af-close').focus();
    await p.keyboard.press('Shift+Tab');
    assert.equal(await p.evaluate(() => document.querySelector('.af-daily-dialog').contains(document.activeElement)), true);
    await p.keyboard.press('Tab');
    assert.equal(await p.evaluate(() => document.querySelector('.af-daily-dialog').contains(document.activeElement)), true);
    await p.keyboard.press('Escape'); await p.locator('.af-daily-dialog').waitFor({ state: 'detached' });
    assert.notEqual(await p.evaluate(() => document.body.style.overflow), 'hidden');
    assert.equal(await p.evaluate(() => document.activeElement.id), 'affiliate-main');
    pass('Native keyboard containment, Escape dismissal and scroll unlock');
    await p.reload(); await absent(p); await p.goto(origin + '/affiliate/store'); await absent(p); await open(p); await absent(p);
    pass('Refresh, nested route navigation and return do not reopen on same day');
    await p.getByRole('button', { name: /profile/i }).click();
    const logout = p.getByRole('button', { name: /sign out|log out/i });
    await logout.click(); await p.waitForURL('**/login'); a.login(); await open(p); await absent(p);
    pass('Logout and repeated login preserve server-owned daily consumption');
    const device = await contextFor('QA-DAILY-A'); const d = await device.pageFor(); await open(d); await absent(d);
    pass('Separate device context does not reopen for the same member');
    await device.context.close(); await a.context.close();
    await browser.close(); browser = await chromium.launch({ headless: true, executablePath: browserExecutable() });
    const restarted = await contextFor('QA-DAILY-A'); const r = await restarted.pageFor(); await open(r); await absent(r);
    pass('Actual browser process restart preserves fixture server eligibility');
    const b = await contextFor('QA-DAILY-B'); const b1 = await b.pageFor(); const b2 = await b.pageFor();
    await Promise.all([open(b1), open(b2)]); await b1.waitForTimeout(2200);
    assert.equal(await b1.locator('.af-daily-dialog[open]').count() + await b2.locator('.af-daily-dialog[open]').count(), 1);
    pass('Different member eligible independently; concurrent tabs get only one display');
    const c1 = await contextFor('QA-DAILY-C'); const c2 = await contextFor('QA-DAILY-C');
    const cp1 = await c1.pageFor(); const cp2 = await c2.pageFor(); await Promise.all([open(cp1), open(cp2)]); await cp1.waitForTimeout(2200);
    assert.equal(await cp1.locator('.af-daily-dialog[open]').count() + await cp2.locator('.af-daily-dialog[open]').count(), 1);
    pass('Concurrent separate device contexts get only one display');
    day = '2026-11-29'; await open(r); await shown(r); await r.getByRole('button', { name: 'Maybe later' }).click();
    await r.locator('.af-daily-dialog').waitFor({ state: 'detached' });
    pass('Next Kolkata calendar day is eligible again; Maybe later closes');
    fail = true; const f = await contextFor('QA-DAILY-FAIL'); const fp = await f.pageFor(); await open(fp); await absent(fp);
    await fp.getByRole('link', { name: 'Zaylo Store', exact: true }).first().click(); await fp.waitForURL('**/affiliate/store');
    pass('API 503 leaves dashboard and navigation usable'); fail = false;
    const intro = await contextFor('QA-DAILY-INTRO', false); const ip = await intro.pageFor(); await open(ip);
    await ip.locator('.af-onboarding[open]').waitFor(); await absent(ip); await ip.getByRole('button', { name: 'Skip for now' }).click(); await shown(ip);
    pass('Existing introduction takes priority before daily popup');
    remainingDayMs = 800;
    const midnight = await contextFor('QA-DAILY-MIDNIGHT'); const mp = await midnight.pageFor(); await open(mp); await shown(mp);
    await mp.locator('.af-daily-dialog').waitFor({ state: 'detached', timeout: 3000 });
    pass('Server-provided midnight deadline closes the previous-day popup'); remainingDayMs = 3600000;
    const carousel = await contextFor('QA-DAILY-CAROUSEL'); const ap = await carousel.pageFor(); await ap.clock.install(); await open(ap); await shown(ap);
    await ap.emulateMedia({ reducedMotion: 'no-preference' }); await ap.waitForTimeout(150);
    await ap.locator('.af-daily-dialog .af-close').focus(); await ap.mouse.move(0, 0);
    const rail = ap.locator('.af-daily-carousel'); const start = Number(await rail.getAttribute('data-index'));
    await ap.clock.fastForward(5100); assert.equal(Number(await rail.getAttribute('data-index')), (start + 1) % 3);
    await rail.getByRole('button', { name: 'Pause promotions' }).click(); await ap.locator('.af-daily-dialog .af-close').focus(); await ap.mouse.move(0,0);
    const paused = await rail.getAttribute('data-index'); await ap.clock.fastForward(10000); assert.equal(await rail.getAttribute('data-index'), paused);
    await rail.getByRole('button', { name: 'Resume promotions' }).click(); await ap.locator('.af-daily-dialog .af-close').focus(); await rail.hover();
    await ap.clock.fastForward(6000); assert.equal(await rail.getAttribute('data-index'), paused);
    await ap.mouse.move(0,0); await rail.getByRole('button', { name: 'Next Promotions' }).focus();
    await ap.clock.fastForward(6000); assert.equal(await rail.getAttribute('data-index'), paused);
    await ap.emulateMedia({ reducedMotion: 'reduce' }); await ap.locator('.af-daily-dialog .af-close').focus();
    await ap.clock.fastForward(10000); assert.equal(await rail.getAttribute('data-index'), paused);
    await rail.getByRole('button', { name: 'Next Promotions' }).click(); assert.notEqual(await rail.getAttribute('data-index'), paused);
    pass('5000ms autoplay, explicit pause, hover/focus pause, reduced-motion manual navigation');
    await rail.locator('.af-promotion-dots button').nth(1).click();
    await rail.getByRole('link').click(); await ap.waitForURL('**/affiliate/learning');
    pass('Slide CTA navigates to the existing learning route');
    fs.writeFileSync(path.join(output, 'results.json'), JSON.stringify({ results, heights, note: 'Production bundle with shared in-memory HTTP fixture; no live backend or database. StrictMode is enabled in the source entry point; production React does not replay development effects.' }, null, 2));
  } finally { await browser.close(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
