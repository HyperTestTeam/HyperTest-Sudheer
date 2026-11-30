# Membership and payment

## Source behavior

The backend exposes applicant membership state and Razorpay order/payment verification and webhook flows. Receipt-related UI is present. The frontend is not authoritative for an entitlement or payment result; use server-confirmed responses.

## Configuration and limits

Provider behavior depends on Razorpay key, secret, webhook, amount/currency and mock-gateway configuration. Never include secret values in documentation or client bundles. The amount configured in source is not an approved price. Live payment behavior was not tested for this documentation change.

## Business decisions

Membership fee, duration, benefits, taxes, refund/chargeback treatment, activation criteria, and support process are **Pending Management Confirmation**. Do not promise automatic activation based only on UI behavior. See [business model](../01-project/business-model.md), [pending decisions](../02-requirements/pending-business-decisions.md), and [API reference](../06-api/api-reference.md).
