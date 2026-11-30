# Payment receipt

The frontend includes a receipt presentation/download flow associated with payment state. A displayed receipt must be based on backend-confirmed payment data; a client-side view alone is not proof of settlement.

The backend has Razorpay order creation, verification and webhook code. Live provider integration, settlement reconciliation, refund handling and the approved receipt/tax format were not validated here. Do not use mock payment state as a real receipt or run live charges as a smoke test.

Membership amount, currency, taxes, refund policy and receipt requirements are **Pending Management Confirmation**. See [membership and payment](membership-and-payment.md), [API reference](../06-api/api-reference.md), and [pending decisions](../02-requirements/pending-business-decisions.md).
