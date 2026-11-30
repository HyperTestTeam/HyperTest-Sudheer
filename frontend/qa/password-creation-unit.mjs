import assert from 'node:assert/strict';
import { passwordFeedback, passwordCreationEnabled, PASSWORD_MIN_LENGTH, PASSWORD_MAX_LENGTH } from '../src/features/auth/passwordCreation.js';
assert.equal(passwordCreationEnabled, false);
assert.equal(PASSWORD_MIN_LENGTH, 8);
assert.equal(PASSWORD_MAX_LENGTH, 128);
for (const value of ['', 'short77', 'a'.repeat(129), ' '.repeat(8), 'a'.repeat(8)+'\n', 'a'.repeat(8)+'\ud800'])
  assert.equal(passwordFeedback(value, value).lengthValid, false);
for (const value of ['password', 'Password', '12345678', 'qwerty123'])
  assert.equal(passwordFeedback(value, value).lengthValid, true, 'Server policy owns common and compromised-password rejection.');
for (const value of ['eight888', '界'.repeat(64), 'a'.repeat(128), ' unique phrase with spaces ', '😀'.repeat(8)]) {
  const feedback = passwordFeedback(value, value);
  assert.equal(feedback.lengthValid, true); assert.equal(feedback.matches, true);
}
assert.equal(passwordFeedback('é'.repeat(8),'e\u0301'.repeat(8)).matches,true);
assert.equal(passwordFeedback('a'.repeat(8),'different').matches,false);
assert.equal(passwordFeedback('a'.repeat(8),'different').mismatch,true);
console.log('Password feedback policy (8-128), Unicode/space handling, length checks and preview-default assertions passed.');
