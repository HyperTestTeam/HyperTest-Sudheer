/**
 * Centralized earnings summary service for the ZayloPe affiliate header.
 * Replace getInitialEarningsSummary() with an authenticated Spring Boot API call when ready.
 */

const inrFormatter = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

export function getInitialEarningsSummary() {
  return {
    redeemedPaise: 0,
    approvedPaise: 0,
    pendingPaise: 0,
  };
}

export function calculateTotalEarningsPaise(summary = {}) {
  const redeemed = Number(summary.redeemedPaise) || 0;
  const approved = Number(summary.approvedPaise) || 0;
  const pending = Number(summary.pendingPaise) || 0;
  return redeemed + approved + pending;
}

export function formatInrFromPaise(paise = 0) {
  const rupees = (Number(paise) || 0) / 100;
  return inrFormatter.format(rupees);
}
