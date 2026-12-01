import assert from 'node:assert/strict';
import { passwordLoginEnabled } from '../src/features/auth/passwordLogin.js';
assert.equal(passwordLoginEnabled, false);
console.log('Password login defaults off outside an explicitly enabled Vite preview.');
