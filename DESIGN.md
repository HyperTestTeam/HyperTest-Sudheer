---
name: ZayloPe interface design reference
description: Current visual conventions for public, onboarding, authentication, and affiliate screens.
---

# ZayloPe design reference

This file records the current frontend direction. It is not a business-policy source, a security assessment, or evidence of formal accessibility conformance. The implementation uses shared CSS and design tokens in `frontend/src/`; check the component styles before introducing new values.

## Visual direction

Use a calm, legible, green-forward interface with a clear hierarchy, compact forms, responsive layouts, and familiar focus behavior. Public pages, applicant onboarding, credential screens, and the affiliate workspace have related but distinct layouts. Do not force them into a single card size or remove existing routes while adjusting a screen.

## Color and typography

| Token | Current value / use |
|---|---|
| Forest | `#083D31`, headings and primary controls |
| Emerald | `#008F63`, active states and accents |
| Lime | `#D4F578`, highlight |
| Mint | `#DCEEDD`, supporting surfaces |
| Warm background | `#F5F8F2` |
| Surface | `#FFFFFF` |
| Surface subtle | `#F9FBF9` |
| Ink | `#142820` |
| Secondary text | `#273E33` |
| Muted text | `#52665C` |
| Border | `#DCE7DE` |
| Error | `#B42318` on a light error surface |

Headings use Manrope where available; body and controls use Inter with system sans-serif fallbacks. Verify token definitions in `frontend/src/Pages/Register/registrationTokens.css`, `frontend/src/Components/Auth/authTokens.css`, and `frontend/src/index.css` before changing them.

## Layout and controls

- Shared authentication surfaces use responsive content widths; registration and credential cards currently target approximately 460px, while payment/status layouts can differ.
- Inputs and buttons generally target 48px height; interactive touch areas should remain usable on small screens.
- Preserve visible labels, keyboard focus, error/status announcements, and reduced-motion behavior.
- Prefer CSS Grid/Flexbox and existing components over a new design dependency.
- The affiliate workspace uses its own `af-*` styles and local illustrations. Its displayed catalog, commissions, campaign information, and metrics are explicitly sample/demo content unless connected to approved server data.

## Accessibility and motion

The code includes accessible labels, focus styles, responsive behavior, and reduced-motion handling in selected components. Do not claim WCAG certification or universal conformance from those patterns or prior screenshots. Run the relevant accessibility checks for changed states and report their exact scope.

## Product and policy boundary

Visual copy must not imply that membership terms, pricing, commissions, rewards, product availability, or payouts have management approval unless separately confirmed. See [pending business decisions](docs/02-requirements/pending-business-decisions.md) and [the UX reference](docs/07-design/user-experience.md).
