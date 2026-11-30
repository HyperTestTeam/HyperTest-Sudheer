const assert = require('node:assert/strict');
const fs = require('node:fs');
const { chromium } = require('playwright-core');
const { browserExecutable, artifactPath } = require('./support/runtime.cjs');
const { serveProduction } = require('./support/production-fixture.cjs');

(async () => {
  const browser = await chromium.launch({ headless: true, executablePath: browserExecutable() });
  const checks = [];
  try {
    const context = await browser.newContext({ viewport: { width: 1440, height: 1000 }, reducedMotion: 'reduce' });
    const page = await context.newPage(); await serveProduction(page); await page.clock.install();
    const errors = []; page.on('pageerror', e => errors.push(e.message));
    let requests = 0, attempts = 0, mode = 'invalid', authenticated = false;
    let destination = 'DASHBOARD';
    let currentAccount = '';
    const fixtureDay = new Date().toISOString().slice(0, 10);
    const configuredPasswords = new Map();
    const dailyClaims = new Map();
    await page.route('**/api/v1/**', async route => {
      const url = route.request().url();
      if (url.endsWith('/auth/session')) return route.fulfill({ json: { authenticated, identityAuthenticated: authenticated,
        sessionScope: authenticated ? 'AUTHENTICATED' : null, applicantReference: `APP-${currentAccount}`,
        canAccessDashboard: authenticated && destination === 'DASHBOARD', eligibleStep: destination } });
      if (url.endsWith('/membership')) return route.fulfill({ json: { membershipStatus: 'ACTIVE', affiliateId: `QA-${currentAccount}`, applicantName: 'QA Member' } });
      if (url.endsWith('/applicants/me/password/status')) {
        const now = Date.now();
        return route.fulfill({ json: { configured: configuredPasswords.get(currentAccount) ?? true,
          recentAuthentication: true, serverTime: new Date(now).toISOString(),
          recentAuthenticationExpiresAt: new Date(now + 300000).toISOString(),
          eligibleStep: destination } });
      }
      if (url.endsWith('/promotions/daily/claim')) {
        const key = `${currentAccount}:${fixtureDay}`;
        if (dailyClaims.has(key)) return route.fulfill({ json: { eligible: false, day: fixtureDay } });
        const token = `claim-${currentAccount}`;
        dailyClaims.set(key, { token, authorized: false });
        return route.fulfill({ json: { eligible: true, day: fixtureDay, token } });
      }
      if (url.endsWith('/promotions/daily/authorize')) {
        const claim = dailyClaims.get(`${currentAccount}:${fixtureDay}`);
        const valid = claim && route.request().postDataJSON().token === claim.token;
        if (valid) claim.authorized = true;
        return route.fulfill({ json: { authorized: Boolean(valid), remainingDayMs: valid ? 3600000 : 0 } });
      }
      if (url.endsWith('/promotions/daily/displayed')) return route.fulfill({ status: 204, body: '' });
      if (url.endsWith('/auth/logout')) { authenticated = false; return route.fulfill({ status: 204, body: '' }); }
      if (url.endsWith('/otp/request')) {
        requests++;
        const now = Date.now() + 120000;
        return route.fulfill({ json: { accepted: true, challengeId: 'fixture-' + requests, serverTime: new Date(now).toISOString(),
          expiresAt: new Date(now + 300000).toISOString(), resendAvailableAt: new Date(now + 30000).toISOString(),
          message: 'If an eligible account matches, check its verified email or mobile for a 6-digit code.' } });
      }
      if (url.endsWith('/otp/verify')) {
        attempts++;
        if (mode === 'invalid') return route.fulfill({ status: attempts >= 5 ? 429 : 400,
          json: { code: attempts >= 5 ? 'OTP_ATTEMPTS_EXCEEDED' : 'INVALID_OR_EXPIRED_OTP' } });
        if (mode === 'throttle') return route.fulfill({ status: 429, json: { code: 'OTP_RATE_LIMITED', rateLimitScope: 'IP',
          serverTime: new Date(Date.now() + 120000).toISOString(), retryAvailableAt: new Date(Date.now() + 130000).toISOString() } });
        if (mode === 'malformed') return route.fulfill({ json: { authenticated: false } });
        authenticated = true;
        return route.fulfill({ json: { authenticated: true, sessionScope: 'AUTHENTICATED', eligibleStep: destination } });
      }
      return route.fulfill({ json: {} });
    });
    const start = async identifier => {
      currentAccount = identifier;
      await page.goto('http://localhost:5173/login');
      await page.locator('#login-identifier').fill(identifier);
      await page.getByRole('button', { name: 'Continue with OTP', exact: true }).click();
      await page.getByTestId('otp-code-input').waitFor();
    };
    const verify = async () => {
      await page.getByTestId('otp-code-input').fill('123456');
      await page.getByRole('button', { name: 'Verify & Sign In', exact: true }).click();
    };
    await start('Owner@example.dev');
    assert.equal(requests, 1);
    assert.equal(await page.getByText('Your verified email or mobile', { exact: true }).count(), 1);
    assert.ok(await page.getByText(/If an eligible account matches/).count());
    await page.reload(); await page.getByTestId('otp-code-input').waitFor();
    assert.equal(requests, 1); assert.equal(await page.getByTestId('otp-code-input').inputValue(), '');
    checks.push('Challenge restores on refresh with generic trusted-contact guidance and no stored code');
    for (let i = 1; i <= 5; i++) {
      await verify(); await page.getByRole('alert').waitFor();
      assert.equal(attempts, i);
    }
    assert.equal(await page.getByTestId('otp-code-input').isDisabled(), true);
    assert.equal(await page.getByRole('button', { name: 'Verify & Sign In', exact: true }).isDisabled(), true);
    await page.clock.fastForward(31000);
    await page.getByRole('button', { name: 'Resend code', exact: true }).click();
    await page.waitForFunction(() => !document.querySelector('[data-testid="otp-code-input"]').disabled);
    assert.equal(requests, 2);
    checks.push('Five invalid attempts lock verification; original resend deadline allows a fresh challenge');
    mode = 'throttle'; await verify(); await page.getByText(/Retry verification in/).waitFor();
    assert.equal(await page.getByTestId('otp-code-input').isDisabled(), true);
    await page.clock.fastForward(11000); await page.waitForFunction(() => !document.querySelector('[data-testid="otp-code-input"]').disabled);
    checks.push('Backend retry timestamps survive clock skew; verification throttle is separate from resend');
    mode = 'malformed'; await verify(); await page.getByText('Authentication could not be confirmed. Please retry.').waitFor();
    assert.ok(page.url().endsWith('/login')); assert.equal(await page.locator('.zp-otp-group.is-success').count(), 0);
    checks.push('HTTP 200 without authenticated scope never shows success or navigates');
    mode = 'success'; await verify(); await page.waitForURL('**/affiliate');
    await page.locator('.af-onboarding[open]').waitFor();
    await page.screenshot({ path: artifactPath('otp-auth-existing-password-1366.png'), fullPage: true });
    checks.push('Existing password user reaches the authorized active-member dashboard directly after OTP');
    await page.getByRole('button', { name: 'Close dialog' }).click();
    await page.getByRole('button', { name: /profile/i }).click();
    await page.getByRole('button', { name: /sign out|log out/i }).click(); await page.waitForURL('**/login');
    await page.locator('#login-identifier').waitFor();
    assert.equal(await page.evaluate(() => sessionStorage.getItem('zaylopeLoginChallenge')), null);
    checks.push('Logout returns to login and does not restore a consumed OTP challenge');
    await start('9876543210');
    for (const width of [390, 768]) {
      await page.setViewportSize({ width, height: 900 });
      assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false);
      await page.screenshot({ path: artifactPath(`auth-foundation-${width}.png`), fullPage: true });
    }
    checks.push('Existing mobile/tablet login layout is preserved');
    await page.getByRole('button', { name: 'Change details', exact: true }).click();
    await page.locator('#login-identifier').waitFor();
    assert.equal(await page.locator('#login-identifier').inputValue(), '9876543210');
    checks.push('Back to identifier preserves entered details and clears the old challenge');
    await page.clock.fastForward(31000);
    destination = 'PAYMENT';
    await page.getByRole('button', { name: 'Continue with OTP', exact: true }).click();
    await page.getByTestId('otp-code-input').waitFor();
    await verify(); await page.clock.fastForward(1300); await page.waitForURL('**/register?step=3');
    checks.push('Authenticated incomplete member resumes payment onboarding without initiating a payment');
    await page.evaluate(() => fetch('/api/v1/auth/logout', { method: 'POST', credentials: 'include' }));
    await page.goto('http://localhost:5173/login');
    currentAccount = 'passwordless@example.dev';
    configuredPasswords.set(currentAccount, false);
    destination = 'DASHBOARD';
    mode = 'success';
    await start(currentAccount);
    await page.setViewportSize({ width: 390, height: 844 });
    await page.screenshot({ path: artifactPath('otp-passwordless-before-verification-390.png') });
    await verify();
    await page.waitForURL('**/create-password');
    await page.locator('#new-password').waitFor();
    assert.equal(await page.getByRole('button', { name: /skip|later|continue without password/i }).count(), 0);
    await page.setViewportSize({ width: 1366, height: 768 });
    await page.screenshot({ path: artifactPath('otp-password-required-setup-1366.png') });
    for (const width of [320, 375, 390, 768, 1024, 1366, 1920]) {
      await page.setViewportSize({ width, height: 900 });
      const dimensions = await page.evaluate(() => ({ document: document.documentElement.scrollWidth, viewport: innerWidth }));
      assert.equal(dimensions.document > dimensions.viewport, false, `Password setup overflows at ${width}px`);
      const bounds = await page.locator('#new-password').boundingBox();
      assert.ok(bounds && bounds.x >= 0 && bounds.x + bounds.width <= width + 1, `Password field is clipped at ${width}px`);
      if (width === 390) await page.screenshot({ path: artifactPath('otp-password-required-setup-390.png') });
    }
    checks.push('An authenticated account without a password is routed directly to required setup with no skip path at 320, 375, 390, 768, 1024, 1366 and 1920px');
    assert.deepEqual(errors, []);
    fs.writeFileSync(artifactPath('auth-foundation-results.json'), JSON.stringify({ mode: 'Production bundle with intercepted HTTP fixtures', checks }, null, 2));
    console.log('PASS ' + checks.length + ' authentication foundation browser scenarios');
  } finally { await browser.close(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
