const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const fs = require('node:fs');
const { chromium } = require('playwright-core');
const { artifactPath, browserExecutable, qaUrl } = require('./support/runtime.cjs');
const { serveProduction } = require('./support/production-fixture.cjs');

async function main() {
  const browser = await chromium.launch({ executablePath: browserExecutable(), headless: true });
  const context = await browser.newContext({ viewport: { width: 1366, height: 900 }, reducedMotion: 'reduce' });
  const page = await context.newPage();
  await serveProduction(page, new URL(qaUrl()).origin, process.env.ZAYLOPE_AUTH_PREVIEW_BUNDLE || '../../dist-password-preview');

  const errors = [];
  const checks = [];
  page.on('pageerror', error => errors.push(error.message));

  let fullName = 'Synthetic Member';
  let mobileVerified = false;
  let mobileChallenge = false;
  let signedOut = false;
  let passwordChangeFailure = '';
  let passwordChangeRequests = 0;
  const validCode = crypto.randomInt(100000, 1000000).toString();
  const invalidCode = String((Number(validCode) + 1) % 1000000).padStart(6, '0');
  const profile = () => ({
    fullName,
    mobileNumber: '+919876543210',
    emailAddress: 'synthetic.member@example.test',
    mobileVerified,
    emailVerified: true,
  });
  const verificationStatus = () => ({
    serverTime: new Date().toISOString(),
    mobile: {
      enabled: true,
      verified: mobileVerified,
      challengeStatus: mobileChallenge ? 'ACTIVE' : 'NONE',
      maskedDestination: '+91 •••••• 3210',
      expiresAt: mobileChallenge ? new Date(Date.now() + 240000).toISOString() : null,
      resendAvailableAt: mobileChallenge ? new Date(Date.now() + 30000).toISOString() : null,
      lockedUntil: null,
    },
    email: {
      enabled: true,
      verified: true,
      challengeStatus: 'NONE',
      maskedDestination: 's•••••••@example.test',
      expiresAt: null,
      resendAvailableAt: null,
      lockedUntil: null,
    },
  });
  const membership = {
    affiliateId: 'QA-SYNTHETIC-01',
    referralCode: 'QA-SYNTHETIC-01',
    status: 'ACTIVE',
    tier: 'LIFETIME',
    activatedAt: '2026-11-20T12:00:00Z',
    applicantName: fullName,
    membershipType: 'LIFETIME',
    membershipStatus: 'ACTIVE',
    affiliateStatus: 'ACTIVE',
    amountPaise: 59900,
    currency: 'INR',
    paymentStatus: 'CAPTURED',
    orderId: 'order_synthetic',
    paymentId: 'pay_synthetic',
    paidAt: '2026-11-20T12:00:00Z',
  };

  await page.route('**/api/v1/**', async route => {
    const request = route.request();
    const { pathname } = new URL(request.url());
    if (pathname.endsWith('/auth/session')) {
      return route.fulfill({ json: signedOut
        ? { authenticated: false }
        : { authenticated: true, sessionScope: 'AUTHENTICATED', canAccessDashboard: true, fullName } });
    }
    if (pathname.endsWith('/applicants/me/membership')) return route.fulfill({ json: membership });
    if (pathname.endsWith('/applicants/me/verification/status')) return route.fulfill({ json: verificationStatus() });
    if (pathname.endsWith('/applicants/me/profile') && request.method() === 'GET') {
      return route.fulfill({ json: profile() });
    }
    if (pathname.endsWith('/applicants/me/profile') && request.method() === 'PUT') {
      const body = request.postDataJSON();
      assert.deepEqual(Object.keys(body), ['fullName']);
      fullName = body.fullName;
      membership.applicantName = fullName;
      return route.fulfill({ json: profile() });
    }
    if (pathname.endsWith('/applicants/me/password/status')) {
      const time = Date.now();
      return route.fulfill({ json: {
        configured: true,
        recentAuthentication: true,
        serverTime: new Date(time).toISOString(),
        recentAuthenticationExpiresAt: new Date(time + 300000).toISOString(),
        eligibleStep: 'DASHBOARD',
      } });
    }
    if (pathname.endsWith('/applicants/me/verification/mobile/send')) {
      mobileChallenge = true;
      const time = Date.now();
      return route.fulfill({ json: {
        serverTime: new Date(time).toISOString(),
        expiresAt: new Date(time + 300000).toISOString(),
        resendAvailableAt: new Date(time + 30000).toISOString(),
        maskedDestination: '+91 •••••• 3210',
      } });
    }
    if (pathname.endsWith('/applicants/me/verification/mobile/verify')) {
      if (request.postDataJSON().code !== validCode) {
        return route.fulfill({ status: 400, json: { code: 'INVALID_OR_EXPIRED_OTP' } });
      }
      mobileVerified = true;
      mobileChallenge = false;
      return route.fulfill({ json: { verified: true } });
    }
    if (pathname.endsWith('/applicants/me/password/change')) {
      const body = request.postDataJSON();
      passwordChangeRequests += 1;
      assert.deepEqual(Object.keys(body).sort(), ['confirmPassword', 'currentPassword', 'password']);
      if (passwordChangeFailure === 'wrong-current') {
        return route.fulfill({ status: 400, json: { code: 'CURRENT_PASSWORD_INVALID' } });
      }
      signedOut = true;
      return route.fulfill({ json: { updated: true, eligibleStep: 'DASHBOARD' } });
    }
    if (pathname.endsWith('/promotions/daily/claim')) return route.fulfill({ json: { eligible: false } });
    if (pathname.endsWith('/auth/logout')) {
      signedOut = true;
      return route.fulfill({ json: { success: true } });
    }
    return route.fulfill({ json: {} });
  });

  try {
    await page.goto(qaUrl('/affiliate/account'));
    await page.getByRole('heading', { name: 'My account' }).waitFor();
    await page.getByLabel('Full name').waitFor();
    assert.equal(new URL(page.url()).searchParams.has('section'), false);
    assert.equal(await page.getByRole('navigation', { name: 'My Account sections' }).getByRole('link').count(), 4);
    checks.push('Profile is the default section with four URL-backed account sections');

    await page.getByLabel('Full name').fill('Synthetic Updated Member');
    await page.getByRole('button', { name: 'Save changes' }).click();
    await page.getByRole('status').filter({ hasText: 'Your profile was updated.' }).waitFor();
    await page.getByRole('link', { name: 'My Account', exact: true }).waitFor();
    assert.equal(fullName, 'Synthetic Updated Member');
    checks.push('Full-name update submits only the allowlisted field and refreshes the shell identity');

    for (const width of [320, 360, 390, 768, 1024, 1366, 1920]) {
      await page.setViewportSize({ width, height: width < 768 ? 844 : 900 });
      const overflow = await page.evaluate(() => ({
        documentWidth: document.documentElement.scrollWidth,
        headerLayout: (() => {
          const header = document.querySelector('.af-header');
          const style = getComputedStyle(header);
          return {
            gap: style.gap,
            padding: style.padding,
            justifyContent: style.justifyContent,
            children: [...header.children].map(element => {
              const rect = element.getBoundingClientRect();
              const itemStyle = getComputedStyle(element);
              return {
                className: element.className,
                left: Math.round(rect.left),
                right: Math.round(rect.right),
                width: Math.round(rect.width),
                margin: itemStyle.margin,
                minWidth: itemStyle.minWidth,
                flexShrink: itemStyle.flexShrink,
              };
            }),
          };
        })(),
        header: ['.af-header', '.af-menu-toggle', '.brand', '.af-search', '.af-quick', '.af-header-action']
          .map(selector => {
            const element = document.querySelector(selector);
            if (!element) return { selector, missing: true };
            const rect = element.getBoundingClientRect();
            return {
              selector,
              display: getComputedStyle(element).display,
              left: Math.round(rect.left),
              right: Math.round(rect.right),
              width: Math.round(rect.width),
            };
          }),
        elements: [...document.querySelectorAll('body *')]
          .map(element => {
            const rect = element.getBoundingClientRect();
            return {
              tag: element.tagName,
              className: typeof element.className === 'string' ? element.className : '',
              text: element.innerText?.slice(0, 60),
              left: Math.round(rect.left),
              right: Math.round(rect.right),
              width: Math.round(rect.width),
            };
          })
          .filter(element => element.width > 0 && (element.left < 0 || element.right > window.innerWidth))
          .slice(0, 12),
      }));
      assert.ok(overflow.documentWidth <= width, `No horizontal overflow at ${width}px: ${JSON.stringify(overflow)}`);
      await page.screenshot({ path: artifactPath(`my-account-${width}.png`), fullPage: true });
    }
    checks.push('Responsive account screenshots and overflow checks at 320, 360, 390, 768, 1024, 1366 and 1920px');

    await page.addScriptTag({ content: fs.readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8') });
    for (const width of [390, 1366]) {
      await page.setViewportSize({ width, height: width === 390 ? 844 : 900 });
      const violations = await page.evaluate(async () => {
        const result = await axe.run(document.querySelector('.af-account-page'), {
          runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21aa'] },
        });
        return result.violations.map(item => ({ id: item.id, targets: item.nodes.map(node => node.target) }));
      });
      assert.deepEqual(violations, [], `Account accessibility checks at ${width}px`);
    }
    checks.push('Automated WCAG 2.1 A/AA account checks at mobile and desktop widths');

    const sectionNav = page.getByRole('navigation', { name: 'My Account sections' });
    await sectionNav.getByRole('link', { name: 'Membership' }).click();
    await page.waitForURL(/section=membership/);
    await page.getByRole('heading', { name: 'Membership', exact: true }).waitFor();
    await page.getByText(/₹599/).waitFor();
    assert.equal(await page.getByRole('button', { name: 'Download receipt' }).isEnabled(), true);
    checks.push('Membership section displays the synthetic captured payment and enables the existing receipt action');

    await sectionNav.getByRole('link', { name: 'Account Security' }).click();
    await page.waitForURL(/section=security/);
    await page.getByRole('heading', { name: 'Account security' }).waitFor();
    await page.getByRole('button', { name: 'Verify now' }).click();
    await page.getByLabel('Mobile 6-digit verification code').fill(invalidCode);
    await page.getByRole('button', { name: 'Verify contact' }).click();
    await page.getByRole('alert').filter({ hasText: 'incorrect, expired or no longer usable' }).waitFor();
    await page.getByLabel('Mobile 6-digit verification code').fill(validCode);
    await page.getByRole('button', { name: 'Verify contact' }).click();
    await page.getByRole('status').filter({ hasText: 'Mobile number verified.' }).waitFor();
    assert.equal(mobileVerified, true);
    checks.push('Security section starts OTP verification, rejects an incorrect code and accepts the current synthetic code');

    await page.getByRole('link', { name: 'Manage Password' }).click();
    await page.waitForURL(/section=password/);
    await page.getByRole('heading', { name: 'Change password' }).waitFor();
    await page.locator('#current-password').waitFor();
    for (const width of [320, 360, 390, 768, 1024, 1366, 1920]) {
      await page.setViewportSize({ width, height: width < 768 ? 844 : 900 });
      assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), `No password form overflow at ${width}px`);
      await page.screenshot({ path: artifactPath(`manage-password-${width}.png`), fullPage: true });
    }
    checks.push('Manage Password form screenshots and overflow checks at all seven requested widths');
    for (const width of [390, 1366]) {
      await page.setViewportSize({ width, height: width === 390 ? 844 : 900 });
      const violations = await page.evaluate(async () => {
        const result = await axe.run(document.querySelector('.af-password-panel'), {
          runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21aa'] },
        });
        return result.violations.map(item => ({ id: item.id, targets: item.nodes.map(node => node.target) }));
      });
      assert.deepEqual(violations, [], `Password form accessibility at ${width}px`);
    }

    await page.locator('#current-password').fill('temporary value cleared by cancel');
    await page.getByRole('button', { name: 'Cancel', exact: true }).click();
    assert.equal(await page.locator('#current-password').count(), 0);
    await page.getByRole('button', { name: 'Change password', exact: true }).click();
    await page.locator('#current-password').waitFor();
    assert.equal(await page.locator('#current-password').inputValue(), '');
    assert.equal(await page.locator('#current-password').getAttribute('autocomplete'), 'current-password');
    assert.equal(await page.locator('#new-password').getAttribute('autocomplete'), 'new-password');
    assert.equal(await page.getByRole('link', { name: 'Forgot current password?' }).getAttribute('href'), '/forgot-password');
    await page.getByRole('button', { name: 'Show current password' }).click();
    assert.equal(await page.locator('#current-password').getAttribute('type'), 'text');
    await page.getByRole('button', { name: 'Hide current password' }).click();
    assert.equal(await page.locator('#current-password').getAttribute('type'), 'password');

    const newPassword = `QA synthetic change ${crypto.randomBytes(6).toString('hex')}`;
    await page.locator('#current-password').fill('synthetic current passphrase');
    await page.locator('#new-password').fill(newPassword);
    await page.locator('#confirm-password').fill(`${newPassword}mismatch`);
    assert.ok(await page.getByRole('button', { name: 'Update password' }).isDisabled());
    await page.getByText("Passwords don't match.", { exact: true }).waitFor();
    assert.equal(passwordChangeRequests, 0);
    await page.locator('#confirm-password').fill(newPassword);
    passwordChangeFailure = 'wrong-current';
    await page.getByRole('button', { name: 'Update password' }).click();
    await page.getByText('The current password could not be verified.', { exact: true }).waitFor();
    assert.equal(passwordChangeRequests, 1);
    passwordChangeFailure = '';
    await page.getByRole('button', { name: 'Update password' }).click();
    await page.waitForURL(/\/login$/);
    await page.getByRole('status').filter({ hasText: 'Password updated successfully. Please sign in again.' }).waitFor();
    assert.equal(passwordChangeRequests, 2);
    checks.push('Inline password change validates confirmation, reports incorrect current password, clears the session and redirects to sign-in');

    assert.deepEqual(errors, []);
    fs.writeFileSync(artifactPath('my-account-results.json'), JSON.stringify({
      passed: true,
      checks,
      browser: 'Chromium',
      api: 'synthetic responses; no real OTP, credentials, membership record or database used',
      screenshots: [
        ...[320, 360, 390, 768, 1024, 1366, 1920].map(width => `my-account-${width}.png`),
        ...[320, 360, 390, 768, 1024, 1366, 1920].map(width => `manage-password-${width}.png`),
      ],
      consoleErrors: errors,
    }, null, 2));
    console.log(JSON.stringify({ passed: true, checks }, null, 2));
  } finally {
    await browser.close();
  }
}

main().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
