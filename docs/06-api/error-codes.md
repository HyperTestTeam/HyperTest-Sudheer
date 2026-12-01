# API errors and troubleshooting

API status codes and response bodies are produced by Spring exception handlers and controllers. Verify the exact response schema in backend source; this document does not define a new contract.

## Diagnosing failures

1. Check the browser network request for the full `/api/v1` path and expected HTTP method.
2. Confirm frontend `VITE_API_BASE_URL` points to the intended API origin and includes `/api/v1`.
3. For cross-origin requests, inspect preflight, `X-Zaylope-Request`, credential inclusion, approved CORS origin, and cookie attributes. Do not solve CORS errors by allowing arbitrary origins.
4. For OTP, Google, SMTP, Razorpay or password flows, verify feature/provider settings without exposing secret values.
5. Use backend logs with sensitive values redacted. Never log OTPs, tokens, passwords, full bank details or identity documents.
6. Check `/actuator/health` for service health; detailed health components are not exposed by the current configuration.

No application runtime validation was performed for this documentation change. See [API reference](api-reference.md), [local setup](../09-development/local-setup.md), and [deployment runbook](../11-deployment/deployment-runbook.md).
