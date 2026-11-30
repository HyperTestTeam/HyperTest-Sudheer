const { chromium } = require('playwright-core');
const assert = require('node:assert/strict');
const { browserExecutable, qaUrl } = require('./support/runtime.cjs');

const widths = [320, 360, 390, 768, 1024, 1440];

(async () => {
  const browser = await chromium.launch({ headless: true, executablePath: browserExecutable() });
  try {
    const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));

    let registrationComplete = false;
    let recoverySessionEstablished = false;
    let mobileSent = false;
    let mobileExpiry;
    let mobileResend;
    const state = () => {
      const serverTime = new Date();
      return {
        serverTime: serverTime.toISOString(),
        deliveryMode: 'MOCK',
        contactVerified: false,
        mobile: {
          maskedDestination: '+91 •••••• 3210',
          verified: false,
          enabled: true,
          expiresAt: mobileSent ? mobileExpiry : null,
          resendAvailableAt: mobileSent ? mobileResend : null,
          challengeStatus: mobileSent ? 'ACTIVE' : 'NOT_SENT',
          remainingAttempts: 5,
          lockedUntil: null,
          deliveryMode: 'MOCK',
        },
        email: {
          maskedDestination: 't••••@example.test',
          verified: recoverySessionEstablished,
          enabled: true,
          expiresAt: null,
          resendAvailableAt: null,
          challengeStatus: 'NOT_SENT',
          remainingAttempts: 5,
          lockedUntil: null,
          deliveryMode: 'MOCK',
        },
      };
    };

    await page.route('http://localhost:8080/api/v1/**', async route => {
      const path = new URL(route.request().url()).pathname;
      const json = (body, status = 200) => route.fulfill({
        status,
        contentType: 'application/json',
        body: JSON.stringify(body),
      });

      if (path.endsWith('/validation/email-policy')) {
        return json({ allowlistEnabled: false, allowedDomains: [], disposableDomains: [] });
      }
      if (path.endsWith('/auth/session')) {
        if (recoverySessionEstablished) {
          return json({
            authenticated: true,
            sessionState: 'ACTIVE',
            sessionScope: 'AUTHENTICATED',
            applicantReference: 'APP-RESPONSIVE',
            eligibleStep: 'VERIFY',
          });
        }
        return json({ code: 'UNAUTHENTICATED', sessionState: 'NONE' }, 401);
      }
      if (path.endsWith('/applicants/register')) {
        registrationComplete = true;
        return json({ status: 'PENDING', message: 'If an eligible account matches, use sign-in or unfinished-registration recovery to continue.' }, 202);
      }
      if (path.endsWith('/auth/recovery/otp/request')) {
        const now = Date.now();
        return json({
          accepted: true,
          challengeId: 'recovery-responsive',
          resendAfterSeconds: 30,
          expiresInSeconds: 300,
          serverTime: new Date(now).toISOString(),
          expiresAt: new Date(now + 300000).toISOString(),
          resendAvailableAt: new Date(now + 30000).toISOString(),
          message: 'If an eligible account matches, check its verified email or mobile for a 6-digit code.',
        });
      }
      if (path.endsWith('/auth/recovery/otp/verify')) {
        recoverySessionEstablished = true;
        return json({
          authenticated: true,
          sessionScope: 'AUTHENTICATED',
          eligibleStep: 'VERIFY',
          fullName: 'Responsive QA',
          maskedMobileNumber: '+91 •••••• 3210',
          maskedEmailAddress: 't••••@example.test',
          mobileVerified: false,
          emailVerified: true,
          emailVerificationMethod: 'OTP',
          draftRecovered: true,
        });
      }
      if (path.endsWith('/verification/status')) return json(state());
      if (path.endsWith('/applicants/me/registration')) {
        return json({ registrationStatus: 'DRAFT', fullName: 'Responsive QA', maskedMobileNumber: '+91 •••••• 3210', maskedEmailAddress: 't••••@example.test' });
      }
      if (path.endsWith('/verification/switch')) return json(state());
      if (path.endsWith('/verification/mobile/send')) {
        mobileSent = true;
        const now = Date.now();
        mobileExpiry = new Date(now + 300000).toISOString();
        mobileResend = new Date(now + 30000).toISOString();
        return json({
          maskedDestination: '+91 •••••• 3210',
          serverTime: new Date(now).toISOString(),
          expiresAt: mobileExpiry,
          resendAvailableAt: mobileResend,
          deliveryMode: 'MOCK',
        });
      }
      return json({ code: 'UNEXPECTED_FIXTURE_REQUEST' }, 400);
    });

    await page.goto(qaUrl('/register?step=2'));
    await page.locator('#full-name').waitFor();
    assert.equal(await page.locator('.zp-verification-container').count(), 0);
    await page.waitForFunction(() => new URL(location.href).searchParams.get('step') === '1');
    await page.locator('#full-name').fill('Responsive QA');
    await page.locator('#mobile-number').fill('9876543210');
    await page.locator('#email-address').fill('responsive@example.com');
    await page.getByRole('button', { name: 'Continue', exact: true }).click();
    await page.locator('#login-identifier').waitFor();
    assert.equal(await page.locator('#login-identifier').inputValue(), 'responsive@example.com');
    await page.getByRole('link', { name: 'Return to registration', exact: true }).click();
    await page.locator('#full-name').waitFor();
    assert.equal(await page.locator('#full-name').inputValue(), 'Responsive QA');
    assert.equal(await page.locator('#mobile-number').inputValue(), '9876543210');
    assert.equal(await page.locator('#email-address').inputValue(), 'responsive@example.com');
    await page.goBack();
    await page.locator('#login-identifier').waitFor();
    await page.getByRole('button', { name: 'Get recovery code', exact: true }).click();
    assert.equal(await page.locator('.zp-verification-container').count(), 0);
    const recoveryCode = page.getByLabel('Email 6-digit verification code', { exact: true });
    await recoveryCode.waitFor();
    await recoveryCode.fill('123456');
    await page.getByRole('button', { name: 'Verify & Continue', exact: true }).click();
    await page.locator('.zp-verification-container').waitFor();
    assert.equal(recoverySessionEstablished, true);
    await page.getByRole('button', { name: 'Send SMS code', exact: true }).click();
    const codeInput = page.getByLabel('Mobile 6-digit verification code', { exact: true });
    await codeInput.waitFor();
    await page.getByText('Development test code generated. No real SMS or email was sent.').waitFor();
    await page.getByText(/Code expires in/).waitFor();
    await page.getByRole('button', { name: /Resend in/ }).waitFor();
    await codeInput.evaluate(input => {
      const transfer = new DataTransfer();
      transfer.setData('text', '123456');
      input.dispatchEvent(new ClipboardEvent('paste', { bubbles: true, clipboardData: transfer }));
    });
    assert.equal(await codeInput.inputValue(), '123456');
    assert.equal(await page.locator('.zp-method-option-dest').count(), 0);

    const measurements = [];
    for (const width of widths) {
      await page.setViewportSize({ width, height: width < 768 ? 760 : 900 });
      await page.waitForTimeout(50);
      const result = await page.evaluate(() => {
        const button = [...document.querySelectorAll('.zp-channel-btn-row button')]
          .find(element => element.textContent.includes('Verify and continue'));
        const bounds = button?.getBoundingClientRect();
        return {
          viewport: innerWidth,
          document: document.documentElement.scrollWidth,
          otpInputMode: document.querySelector('[data-testid="otp-code-input"]')?.getAttribute('inputmode'),
          otpAutocomplete: document.querySelector('[data-testid="otp-code-input"]')?.getAttribute('autocomplete'),
          primaryButtonVisible: Boolean(bounds && bounds.width > 0 && bounds.height > 0),
          primaryButtonInViewport: Boolean(bounds && bounds.left >= 0 && bounds.right <= innerWidth),
        };
      });
      assert.equal(result.document <= result.viewport, true, `horizontal overflow at ${width}px`);
      assert.equal(result.otpInputMode, 'numeric');
      assert.equal(result.otpAutocomplete, 'one-time-code');
      assert.equal(result.primaryButtonVisible, true);
      assert.equal(result.primaryButtonInViewport, true);
      measurements.push(result);
    }

    assert.deepEqual(errors, []);
    console.log(JSON.stringify({
      passed: true,
      directStepProtected: true,
      registrationHandoffUsesRecovery: registrationComplete,
      otpProofEstablishedSessionBeforeStepTwo: recoverySessionEstablished,
      widths: measurements,
      runtimeErrors: errors,
    }));
  } finally {
    await browser.close();
  }
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
