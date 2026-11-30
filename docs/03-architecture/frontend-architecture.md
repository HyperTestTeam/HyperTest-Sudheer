# Frontend architecture

The frontend is a React SPA built with Vite. Main source is in `frontend/src/`; public assets are in `frontend/public/`. Routing is configured in `src/App.jsx`; API access is centralized in `src/Services/api.js`.

## Runtime and build

- React 19.3.1, Vite 8.3.6, React Router 7.18.5.
- Local development baseline: Node.js 22.13+ and npm; Node is not pinned in `package.json`.
- Commands from `frontend\`: `npm ci`, `npm run lint`, `npm run build`.
- Production output: `frontend\dist\`.
- Local API origin/configuration uses `VITE_API_BASE_URL`; code expects the `/api/v1` prefix in its configured base URL. `withCredentials` is enabled and requests include `X-Zaylope-Request`.

Password routes/controls and Google login depend on feature configuration and provider settings. Affiliate product/campaign/earnings views use demonstration content; do not present them as live commerce or commissions. For route list, API dependencies, and caveats, see [feature traceability](feature-traceability.md) and [local setup](../09-development/local-setup.md).
