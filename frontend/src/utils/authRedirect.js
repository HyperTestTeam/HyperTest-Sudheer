/**
 * Centralized post-authentication destination resolver for ZayloPe.
 * Uses server-reported eligibility; the affiliate layout confirms active membership.
 */
export const WELCOME_ROUTE = '/affiliate';

export function hasActiveMembership(membership) {
  return membership?.membershipStatus === 'ACTIVE' && Boolean(membership?.affiliateId);
}

export function resolvePostAuthRoute(eligibleStep) {
  switch (eligibleStep) {
    case 'DASHBOARD':
    case 'WELCOME':
      return WELCOME_ROUTE;
    case 'MEMBERSHIP_OVERVIEW':
      return '/welcome';
    case 'ACCOUNT':
      return '/register?step=1';
    case 'VERIFY':
      return '/register?step=2';
    case 'PAYMENT':
    case 'REVIEW':
      return '/register?step=3';
    case 'PAYMENT_STATUS':
    case 'STATUS':
    case 'ACTIVATION_RECOVERY':
    case 'RESTRICTED':
      return '/register?step=4';
    default:
      return '/register';
  }
}
