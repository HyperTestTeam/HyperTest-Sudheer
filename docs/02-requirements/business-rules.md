# Business rules

## Interpretation

The rules below distinguish observable source behavior from approved product policy. Do not use implementation details, test fixtures, demo content, or configuration defaults as management authorization.

## Source-observable behavior

- Registration and verification APIs validate and persist applicant state.
- OTP challenges use purpose-specific flows and configured delivery.
- Membership and payment responses are server-derived; frontend display is not authority for payment or entitlement.
- Password, document, bank, and OTP capabilities have configuration and security dependencies.
- Daily-promotion records are associated with applicant/date and have claim/authorization/display acknowledgement operations.
- Affiliate catalog and earnings content in the frontend is demonstration content, not an actual inventory, commission, or payout record.

## Pending Management Confirmation

Required identity/verification fields; account approval criteria; membership price, entitlement and term; payment/refund/tax treatment; referral eligibility, attribution window, commission calculation, reversals and payouts; promotion eligibility and rewards; document purpose/access/deletion/retention; supported contact-change procedure; and legal/consent notices. Refer to [the decision register](pending-business-decisions.md).

Do not make these rules stricter or broader in documentation until management records the decision. Implementation remains subject to applicable legal and security review.
