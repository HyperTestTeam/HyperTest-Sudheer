import assert from 'node:assert/strict';
import test from 'node:test';
import { restorationNotice } from './registrationState.js';

test('password setup authorization is not presented as a connection failure', () => {
  const notice = restorationNotice({
    response: {
      status: 403,
      data: {
        code: 'PASSWORD_SETUP_REQUIRED',
        sessionState: 'PASSWORD_SETUP_REQUIRED',
      },
    },
  });

  assert.equal(notice.kind, 'password-setup');
  assert.equal(notice.retry, false);
  assert.match(notice.message, /password/i);
});

test('actual service failures retain a retry action', () => {
  const notice = restorationNotice({ response: { status: 503, data: {} } });

  assert.equal(notice.kind, 'service');
  assert.equal(notice.retry, true);
});

test('backend-disabled password setup is not presented as a connection failure', () => {
  const notice = restorationNotice({
    response: {
      status: 404,
      data: { code: 'PASSWORD_CREATION_DISABLED' },
    },
  });

  assert.equal(notice.kind, 'password-setup-unavailable');
  assert.equal(notice.retry, false);
});
