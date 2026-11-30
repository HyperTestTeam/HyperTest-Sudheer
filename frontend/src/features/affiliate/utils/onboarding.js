// This preference never participates in session or membership decisions.
// Hash the public affiliate identifier so storage contains no name, email or raw ID.
export async function onboardingPreferenceKey(affiliateId) {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(affiliateId));
  const identifier = Array.from(new Uint8Array(digest), byte => byte.toString(16).padStart(2, '0')).join('');
  return `zaylope-affiliate-intro-v2:${identifier}`;
}
