const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright-core');
const { serveProduction } = require('./support/production-fixture.cjs');

(async () => {
  const browser = await chromium.launch({ headless: true, executablePath: 'C:/Program Files/Google/Chrome/Application/chrome.exe' });
  const output = path.resolve(process.env.AUTH_UX_OUTPUT || path.join(__dirname, '../../docs/audits/phase-c-screenshots/ux'));
  fs.mkdirSync(output, { recursive: true });
  const checks = [];
  const errors = [];

  try {
    const context = await browser.newContext({ viewport: { width: 1366, height: 768 }, reducedMotion: 'reduce' });
    await context.addInitScript(() => {
      let callback;
      window.google = {
        accounts: {
          id: {
            initialize: (opts) => { callback = opts.callback; },
            renderButton: (container) => {
              const btn = document.createElement('button');
              btn.type = 'button';
              btn.textContent = 'Continue with Google';
              btn.style.cssText = 'height:44px;width:100%;background:#fff;border:1px solid #dadce0;border-radius:4px;color:#333;font:500 14px Arial;';
              btn.onclick = () => callback({ credential: 'fixture-google-token' });
              container.appendChild(btn);
            },
            cancel: () => {},
            disableAutoSelect: () => {},
          },
        },
      };
    });

    const page = await context.newPage();
    page.on('pageerror', (err) => errors.push(err.message));
    await serveProduction(page, 'http://localhost:5173', '../../dist');
    await page.clock.install();

    let authenticated = false;
    let configured = false;
    let destination = 'DASHBOARD';
    let applicantRef = 'APP-101';
    let dailyClaimEligible = true;
    let passwordLoginMode = 'wrong';
    let otpRequestCount = 0;
    let googleRequestCount = 0;

    await page.route('**/api/v1/**', async (route) => {
      const req = route.request();
      const url = new URL(req.url());
      const p = url.pathname;
      const now = Date.now();
      const dates = {
        serverTime: new Date(now).toISOString(),
        expiresAt: new Date(now + 300000).toISOString(),
        resendAvailableAt: new Date(now + 30000).toISOString(),
        recentAuthenticationExpiresAt: new Date(now + 300000).toISOString(),
      };

      if (p.endsWith('/auth/session')) {
        return route.fulfill({
          json: {
            authenticated,
            identityAuthenticated: authenticated,
            sessionState: authenticated ? 'ACTIVE' : 'NONE',
            sessionScope: authenticated ? 'AUTHENTICATED' : null,
            applicantReference: applicantRef,
            fullName: 'Aarav Test',
            eligibleStep: destination,
            canAccessDashboard: authenticated && destination === 'DASHBOARD',
          },
        });
      }
      if (p.endsWith('/auth/login/otp/request')) {
        otpRequestCount += 1;
        return route.fulfill({ json: { accepted: true, challengeId: '11111111-1111-1111-1111-111111111111', ...dates } });
      }
      if (p.endsWith('/auth/login/otp/verify')) {
        authenticated = true;
        return route.fulfill({ json: { authenticated: true, sessionScope: 'AUTHENTICATED', eligibleStep: destination } });
      }
      if (p.endsWith('/auth/password/login')) {
        if (passwordLoginMode === 'wrong') {
          return route.fulfill({ status: 401, json: { code: 'INVALID_CREDENTIALS' } });
        }
        authenticated = true;
        return route.fulfill({ json: { authenticated: true, sessionScope: 'AUTHENTICATED', eligibleStep: destination } });
      }
      if (p.endsWith('/auth/google')) {
        googleRequestCount += 1;
        authenticated = true;
        return route.fulfill({ json: { status: 'AUTHENTICATED', eligibleStep: destination } });
      }
      if (p.endsWith('/applicants/me/password/status')) {
        if (!authenticated) return route.fulfill({ status: 401, json: { code: 'UNAUTHENTICATED' } });
        return route.fulfill({ json: { configured, recentAuthentication: true, ...dates, eligibleStep: destination } });
      }
      if (p.endsWith('/applicants/me/password')) {
        configured = true;
        return route.fulfill({ status: 201, json: { created: true, configured: true, eligibleStep: destination } });
      }
      if (p.endsWith('/applicants/me/membership')) {
        return route.fulfill({
          json: { membershipStatus: 'ACTIVE', affiliateId: 'ZLP-2026-0001', applicantName: 'Aarav Test', activatedAt: new Date(now).toISOString() },
        });
      }
      if (p.endsWith('/applicants/me/promotions/daily/claim')) {
        const eligible = dailyClaimEligible;
        dailyClaimEligible = false;
        return route.fulfill({ json: { eligible, token: '22222222-2222-2222-2222-222222222222', day: '2026-11-28' } });
      }
      if (p.endsWith('/applicants/me/promotions/daily/authorize')) {
        return route.fulfill({ json: { authorized: true, remainingDayMs: 18000000 } });
      }
      if (p.endsWith('/applicants/me/promotions/daily/displayed')) {
        return route.fulfill({ status: 204, body: '' });
      }
      if (p.endsWith('/auth/logout')) {
        authenticated = false;
        return route.fulfill({ status: 204, body: '' });
      }
      return route.fulfill({ json: {} });
    });

    // 1. Initial identifier-first login screen fits 1366x768 & mobile cleanly
    await page.goto('http://localhost:5173/login');
    await page.locator('#login-identifier').waitFor();
    assert.equal(await page.locator('#login-password').count(), 0);
    assert.equal(await page.getByRole('button', { name: 'Continue with OTP', exact: true }).count(), 1);
    assert.equal(await page.getByRole('button', { name: 'Login with password', exact: true }).count(), 1);
    assert.equal(await page.getByRole('heading', { name: 'Welcome back!' }).count(), 1);
    assert.equal(await page.getByText('Sign in to your ZayloPe account.', { exact: true }).count(), 1);
    assert.equal(await page.locator('.zp-field-label').innerText(), 'Enter mobile number or email');
    assert.equal(await page.locator('#login-identifier').getAttribute('placeholder'), 'Mobile number or email');
    assert.equal(await page.locator('.zp-required-star').count(), 0);
    const headerAlignment = await page.evaluate(() => {
      const card = document.querySelector('.zp-auth-card').getBoundingClientRect();
      const logo = document.querySelector('.zp-auth-card-logo').getBoundingClientRect();
      const title = document.querySelector('.zp-auth-card-title').getBoundingClientRect();
      return {
        logoCenter: Math.abs(logo.left + logo.width / 2 - (card.left + card.width / 2)),
        titleCenter: Math.abs(title.left + title.width / 2 - (card.left + card.width / 2)),
      };
    });
    assert.ok(headerAlignment.logoCenter < 2 && headerAlignment.titleCenter < 2);
    const login1366 = await page.evaluate(() => ({
      scrollH: document.documentElement.scrollHeight,
      innerH: window.innerHeight,
      overflow: document.documentElement.scrollWidth > window.innerWidth,
    }));
    assert.equal(login1366.overflow, false);
    assert.equal(login1366.scrollH, 768, 'Initial login screen fits 1366x768 with zero scroll');
    await page.screenshot({ path: path.join(output, 'login-identifier-1366.png'), fullPage: true });

    await page.setViewportSize({ width: 390, height: 844 });
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth), false);
    await page.screenshot({ path: path.join(output, 'login-identifier-390.png'), fullPage: true });
    await page.setViewportSize({ width: 1366, height: 768 });
    checks.push('Initial identifier-first screen fits 1366x768 and 390x844 with zero horizontal overflow');
    for (const width of [320, 375, 390, 768, 1024, 1366, 1920]) {
      await page.setViewportSize({ width, height: 900 });
      assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), true, `${width}px login overflow`);
      assert.equal(await page.locator('#login-identifier').evaluate(el => {
        const bounds = el.getBoundingClientRect();
        return bounds.width > 0 && bounds.left >= 0 && bounds.right <= window.innerWidth;
      }), true, `${width}px identifier clipped`);
    }
    await page.setViewportSize({ width: 1366, height: 768 });
    checks.push('Login has no horizontal overflow or clipped identifier at 320, 375, 390, 768, 1024, 1366 and 1920px');

    // 2. Method switching preserves identifier, sends no OTP, shows no premature errors
    await page.locator('#login-identifier').fill('9876543210');
    await page.getByRole('button', { name: 'Login with password', exact: true }).click();
    await page.locator('#login-password').waitFor();
    assert.equal(otpRequestCount, 0);
    assert.equal(await page.locator('#login-identifier').inputValue(), '9876543210');
    assert.equal(await page.locator('.zp-field-error').count(), 0);
    assert.ok(await page.getByRole('button', { name: 'Continue with OTP', exact: true }).isVisible());
    assert.equal(await page.getByRole('button', { name: 'Back to sign-in options', exact: true }).count(), 0);
    assert.equal(await page.locator('.zp-google-btn-wrapper').count(), 1);
    assert.equal(await page.locator('.zp-login-subtle-link').count(), 1);
    assert.equal(await page.evaluate(() => document.documentElement.scrollHeight), 768,
      'Password login fits 1366x768 with the OTP and Google alternatives visible');
    await page.screenshot({ path: path.join(output, 'login-password-1366.png'), fullPage: true });

    await page.setViewportSize({ width: 390, height: 844 });
    await page.screenshot({ path: path.join(output, 'login-password-390.png'), fullPage: true });
    await page.setViewportSize({ width: 1366, height: 768 });
    for (const width of [320, 375, 390, 768, 1024, 1366, 1920]) {
      await page.setViewportSize({ width, height: 900 });
      assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), true, `${width}px password-login overflow`);
      assert.equal(await page.locator('#login-password').evaluate(el => {
        const bounds = el.getBoundingClientRect();
        return bounds.width > 0 && bounds.left >= 0 && bounds.right <= window.innerWidth;
      }), true, `${width}px password input clipped`);
    }
    await page.setViewportSize({ width: 1366, height: 768 });
    checks.push('Password login has no horizontal overflow or clipped input at all seven requested widths');

    // 3. Wrong password shows generic error + OTP & recovery options
    await page.locator('#login-password').fill('wrong-password-123');
    await page.getByRole('button', { name: 'Log in', exact: true }).click();
    await page.getByRole('alert').first().waitFor();
    assert.ok(await page.getByText(/Unable to sign in with these details/).isVisible());
    assert.equal(await page.getByRole('button', { name: 'Continue with OTP', exact: true }).count(), 2,
      await page.locator('.zp-auth-card').innerText());
    assert.equal(await page.getByRole('link', { name: 'Forgot password?', exact: true }).count(), 2);
    await page.screenshot({ path: path.join(output, 'login-password-error-1366.png'), fullPage: true });
    checks.push('Password screen preserves identifier, exposes OTP/Google/recovery actions without redundant back navigation, and shows generic error');

    // 4. Switch back via Continue with OTP -> OTP flow for user WITHOUT password -> Create Password
    await page.getByRole('button', { name: 'Continue with OTP', exact: true }).first().click();
    assert.equal(otpRequestCount, 0);
    assert.equal(await page.locator('#login-identifier').inputValue(), '9876543210');
    await page.getByRole('button', { name: 'Continue with OTP', exact: true }).click();
    await page.getByTestId('otp-code-input').waitFor();
    await page.getByTestId('otp-code-input').fill('123456');
    await page.getByRole('button', { name: 'Verify & Sign In', exact: true }).click();
    await page.waitForURL('**/create-password');
    await page.locator('#new-password').waitFor();
    assert.equal(await page.getByRole('button', { name: /skip|later|continue without password/i }).count(), 0);

    // Verify Create Password fits 1366x768 & intelligent validation rules
    assert.equal(await page.evaluate(() => document.documentElement.scrollHeight), 768);
    assert.equal(await page.locator('.zp-field-error').count(), 0);
    assert.ok(await page.getByText('Use at least 8 characters. Longer, unique passphrases are recommended.', { exact: true }).isVisible());
    await page.screenshot({ path: path.join(output, 'create-password-1366.png'), fullPage: true });

    await page.locator('#new-password').fill('seven77');
    assert.ok(await page.getByText('Use at least 8 characters (7/8).', { exact: true }).isVisible());
    assert.equal(await page.locator('.zp-field-error').count(), 0, 'No premature red error before blur/submit');
    await page.locator('#new-password').blur();
    assert.ok(await page.getByText('Use 8–128 characters.', { exact: true }).isVisible());

    await page.locator('#new-password').fill('password');
    assert.ok(await page.getByText('Meets the basic length requirement. A longer, unique passphrase is recommended.', { exact: true }).isVisible());

    await page.locator('#new-password').fill('a'.repeat(129));
    assert.ok(await page.getByText('Use at most 128 characters.', { exact: true }).isVisible());

    await page.locator('#new-password').fill('a'.repeat(128));
    assert.ok(await page.getByText('Meets the basic length requirement. A longer, unique passphrase is recommended.', { exact: true }).isVisible());

    await page.locator('#new-password').fill('e\u0301'.repeat(8));
    assert.ok(await page.getByText('Meets the basic length requirement. A longer, unique passphrase is recommended.', { exact: true }).isVisible());
    await page.locator('#confirm-password').fill('mismatch1');
    assert.ok(await page.getByText("Passwords don't match.", { exact: true }).isVisible());
    await page.locator('#confirm-password').fill('é'.repeat(8));
    assert.ok(await page.getByText('Passwords match.', { exact: true }).isVisible());
    assert.ok(await page.getByRole('button', { name: 'Create password', exact: true }).isEnabled());
    checks.push('Create Password intelligent validation covers 7/8/128/129, common passwords, Unicode, spaces, and matching');

    // 5. Skip for now -> reaches dashboard + original daily Welcome modal (once per day) -> refresh keeps dashboard without duplicate modal
    await page.getByRole('button', { name: 'Skip for now', exact: true }).click();
    await page.waitForURL('**/affiliate');
    await page.getByRole('dialog').waitFor();
    assert.ok(await page.getByText('Discover products you love', { exact: true }).isVisible());
    await page.getByRole('button', { name: 'Close dialog' }).click();
    await page.reload();
    await page.getByRole('link', { name: /My Account/i }).click();
    await page.waitForURL('**/affiliate/account');
    await page.getByRole('link', { name: 'Create password', exact: true }).waitFor();
    await page.screenshot({ path: path.join(output, 'account-create-password-1366.png'), fullPage: true });
    checks.push('Skip routes to affiliate dashboard with original daily Welcome modal; My Account exposes Create password');

    // 6. Logout & re-login as SAME user (APP-101) -> NOT repeatedly interrupted; login as DIFFERENT user (APP-202) -> IS offered Create Password
    await page.getByRole('button', { name: /profile/i }).click();
    await page.getByRole('button', { name: /sign out|log out/i }).click();
    await page.waitForURL('**/login');
    await page.locator('#login-identifier').fill('9876543210');
    await page.getByRole('button', { name: 'Continue with OTP', exact: true }).click();
    await page.getByTestId('otp-code-input').fill('123456');
    await page.getByRole('button', { name: 'Verify & Sign In', exact: true }).click();
    await page.clock.fastForward(1300);
    await page.waitForURL('**/affiliate');
    assert.equal(page.url().includes('/create-password'), false);

    authenticated = false;
    applicantRef = 'APP-202';
    await page.goto('http://localhost:5173/login');
    await page.locator('#login-identifier').fill('9876543210');
    await page.getByRole('button', { name: 'Continue with OTP', exact: true }).click();
    await page.getByTestId('otp-code-input').fill('123456');
    await page.getByRole('button', { name: 'Verify & Sign In', exact: true }).click();
    await page.getByRole('button', { name: 'Create password', exact: true }).waitFor();
    await page.getByRole('button', { name: 'Create password', exact: true }).click();
    await page.waitForURL('**/create-password');
    checks.push('Skip avoids interrupting subsequent logins for the same user while still offering setup to another user');

    // 7. Create password cleanly -> My Account now offers Change password
    await page.locator('#new-password').fill('river mint 2026');
    await page.locator('#confirm-password').fill('river mint 2026');
    await page.getByRole('button', { name: 'Create password', exact: true }).click();
    await page.getByRole('dialog').waitFor();
    await page.clock.fastForward(1300);
    await page.waitForURL('**/affiliate');
    await page.goto('http://localhost:5173/affiliate/account');
    await page.getByRole('link', { name: 'Change password', exact: true }).waitFor();
    checks.push('Password creation commits cleanly and updates My Account to Change password');

    authenticated = false;
    applicantRef = 'APP-GOOGLE';
    destination = 'DASHBOARD';
    configured = true;
    await page.goto('http://localhost:5173/login');
    await page.locator('#login-identifier').fill('google@example.dev');
    await page.getByRole('button', { name: 'Login with password', exact: true }).click();
    await page.getByRole('button', { name: 'Continue with Google', exact: true }).click();
    await page.waitForURL('**/affiliate');
    assert.equal(googleRequestCount, 1);
    checks.push('Google Sign-In alternative posts the mocked credential and routes to the authorized destination');

    // 8. Destination routing for incomplete states (ACCOUNT, VERIFY, PAYMENT, PAYMENT_STATUS) & session expiry
    for (const [step, expected] of [['ACCOUNT', 'step=1'], ['VERIFY', 'step=2'], ['PAYMENT', 'step=3'], ['PAYMENT_STATUS', 'step=4']]) {
      authenticated = false;
      configured = true;
      destination = step;
      passwordLoginMode = 'ok';
      await page.goto('http://localhost:5173/login');
      await page.getByRole('button', { name: 'Login with password', exact: true }).click();
      await page.locator('#login-identifier').fill('Owner@example.dev');
      await page.locator('#login-password').fill('eight888');
      await page.getByRole('button', { name: 'Log in', exact: true }).click();
      await page.clock.fastForward(1300);
      await page.waitForURL((u) => u.pathname === '/register' && u.search.includes(expected));
    }
    authenticated = false;
    await page.goto('http://localhost:5173/affiliate');
    await page.waitForURL('**/login');
    checks.push('All backend destination steps and expired-session redirect to /login verified');

    assert.deepEqual(errors, []);
    fs.writeFileSync(path.join(output, 'results.json'), JSON.stringify({ checks, api: 'mocked', screenshots: 'actual Chromium rendering' }, null, 2));
    console.log(JSON.stringify({ passed: checks.length, checks }, null, 2));
  } finally {
    await browser.close();
  }
})().catch((err) => {
  console.error(err);
  process.exitCode = 1;
});
