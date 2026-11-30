const assert = require('node:assert/strict');
const { chromium } = require('playwright-core');
const { serveProduction } = require('./support/production-fixture.cjs');
const { browserExecutable, artifactPath } = require('./support/runtime.cjs');

(async () => {
  const browser = await chromium.launch({ headless: true, executablePath: browserExecutable() });
  try {
    const page = await browser.newPage({ viewport: { width: 390, height: 844 }, reducedMotion: 'reduce' });
    await serveProduction(page);
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    await page.route('**/api/v1/**', route => {
      const path = new URL(route.request().url()).pathname;
      if (path.endsWith('/auth/registration/otp/verify')) return route.fulfill({ json: {
        authenticated: true, sessionScope: 'ONBOARDING', eligibleStep: 'VERIFY',
        mobileVerified: false, emailVerified: true,
      } });
      if (path.endsWith('/auth/session')) return route.fulfill({ json: {
        authenticated: true, sessionState: 'ACTIVE', sessionScope: 'ONBOARDING',
        eligibleStep: 'VERIFY', applicantReference: 'APP-SYNTHETIC',
        mobileVerified: false, emailVerified: true,
      } });
      if (path.endsWith('/applicants/me/verification/status')) return route.fulfill({ json: {
        serverTime: new Date().toISOString(), mobile: { verified: false, enabled: true },
        email: { verified: true, enabled: true },
      } });
      if (path.endsWith('/applicants/me/registration')) return route.fulfill({ json: {
        registrationStatus: 'DRAFT', fullName: 'Synthetic Applicant',
      } });
      if (path.endsWith('/validation/email-policy')) return route.fulfill({ json: {
        allowedDomains: [], disposableDomains: [],
      } });
      return route.fulfill({ json: {} });
    });
    await page.goto('http://localhost:5173/register');
    const now = Date.now();
    await page.evaluate(value => {
      history.pushState({ usr: value, key: 'synthetic-registration', idx: 1 }, '', '/register/verify');
    }, { email: 'new@custom-domain.dev', mobileNumber: '9876543210', challenge: {
      challengeId: 'synthetic-opaque-challenge', receivedAt: now,
      serverTime: new Date(now).toISOString(), expiresAt: new Date(now + 300000).toISOString(),
      resendAvailableAt: new Date(now + 30000).toISOString(),
    } });
    await page.reload();
    await page.getByRole('heading', { name: 'Verify your contact details' }).waitFor();
    assert.match(await page.locator('.zp-segment-counter').innerText(), /Step 2 of 5/i);
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
    await page.screenshot({ path: artifactPath('registration-verification-mobile.png'), fullPage: true });
    await page.getByLabel('Six-digit email code').fill('123456');
    await page.getByRole('button', { name: 'Verify email' }).click();
    await page.waitForURL('**/register?step=2');
    assert.deepEqual(errors, []);
    console.log('Registration challenge fixture: passed mobile viewport, OTP proof, and Step 2 navigation.');
  } finally { await browser.close(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
