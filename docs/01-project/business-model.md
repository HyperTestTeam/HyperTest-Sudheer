# Business model

## Status

The product's commercial model is **Pending Management Confirmation**. Code, configuration defaults, historical documents, user-interface copy, and test fixtures are not management approval. Record decisions in [pending business decisions](../02-requirements/pending-business-decisions.md).

## Behavior present in source

- The backend contains Razorpay order creation, payment verification/webhook handling, membership status, and affiliate ID modules.
- The amount/currency are supplied through backend Razorpay configuration; the source's configured default must not be presented as an approved fee.
- Membership access is evaluated by backend policy and payment/contact/submission state; do not describe source behavior as a guaranteed activation promise.
- The frontend includes receipt display/download and an affiliate workspace. The affiliate catalog, campaigns, and earnings examples are demonstrations, not live commerce or payable earnings.

## Decisions still required

Management must confirm the service/program being offered, whether there is a paid membership, amount/currency/tax/refund terms, membership duration and benefits, review/activation rules, referral attribution, commission/reversal rules, and payout terms. No commissions or wallet balance should be represented as real until server-authoritative services and approved rules are in place.

See [membership and payment](../04-modules/membership-and-payment.md), [implementation status](../12-project-status/implementation-status.md), and [feature traceability](../03-architecture/feature-traceability.md).
