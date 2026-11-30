import { onboardingPreferenceKey } from '../src/features/affiliate/utils/onboarding.js';
import test from 'node:test';
import assert from 'node:assert/strict';
test('introduction preferences are stable, scoped per user, and contain no raw identifier', async () => {
 const a=await onboardingPreferenceKey('QA-MEMBER-A');
 assert.equal(a,await onboardingPreferenceKey('QA-MEMBER-A'));
 assert.notEqual(a,await onboardingPreferenceKey('QA-MEMBER-B'));
 assert.match(a,/^zaylope-affiliate-intro-v2:[a-f0-9]{64}$/);
 assert.ok(!a.includes('QA-MEMBER'));
});
