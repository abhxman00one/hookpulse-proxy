# Security Policy

## Supported Versions

HookPulse is currently at `0.1.0-SNAPSHOT` (MVP). Security fixes are applied to the latest commit on the default branch.

## Reporting a Vulnerability

If you discover a security issue, please **do not open a public GitHub issue**. Instead, report it privately via the repository's GitHub Security Advisory tab or by contacting the maintainer directly with:

- A clear description of the issue and its potential impact
- Steps or a proof-of-concept to reproduce it
- Any suggested fix, if you have one

I aim to acknowledge reports within 72 hours.

## Security Notes for Self-Hosting

HookPulse is designed as a lightweight local/internal webhook proxy MVP. Before exposing an instance to the public internet, add the following controls:

- **Authentication:** Set `HOOKPULSE_API_KEY` to protect all `/api/**` management endpoints (via `X-API-Key` or `Authorization: Bearer <key>`) while keeping `/ingest/**` public for webhook providers. For multi-user deployments, place the dashboard behind a reverse proxy with OIDC/SSO.
- **SSRF protection:** Enabled by default (`HOOKPULSE_ALLOW_PRIVATE_TARGETS=false`). HookPulse validates target URLs on route creation and again before each delivery, blocks private/loopback/link-local/CGNAT/ULA IP ranges, and disables outbound HTTP redirects. Keep `HOOKPULSE_ALLOW_PRIVATE_TARGETS=false` in production.
- **Rate limiting & payload caps:** Enforce request size limits and per-route rate limits at your reverse proxy or gateway.
- **Credentials & secrets:** Never commit `.env` files. Override `DB_USER`, `DB_PASSWORD`, and signing secrets via environment variables or a secret manager.
- **CORS:** Restrict `CorsConfig` allowed origin patterns to your actual frontend domain in production.
- **TLS:** Terminate HTTPS in front of HookPulse in production.
