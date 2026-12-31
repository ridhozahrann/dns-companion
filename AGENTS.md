# Engineering instructions

Read README.md, docs/PRD.md and relevant feature, API, privacy and testing documents before editing. User-approved scope overrides proposals; record new decisions in the relevant docs. Resolve contradictions before coding; never invent API endpoints or silently expand scope.

## Non-negotiable
- Kotlin/Jetpack Compose, Android, local-first, English default. No account backend, analytics SDK, ad SDK, telemetry, VPN or DNS interception.
- Never collect real API keys in chat, source, samples, tests, crash reports or CI. Use fake credentials; secure local storage only.
- Explicit account + profile identity on every remote operation. Respect owner/editor/viewer. Never re-use an interceptor with the wrong account.
- Parse both HTTP status and API error envelope. On uncertain write, reconcile by reading before retrying. Never assume list PATCH merges arrays.
- Destructive and batch changes require preview, explicit confirmation, snapshot and verification; rollback is best effort, never promise server atomicity.
- Preserve unknown configuration fields; don't send them back blindly. No undocumented endpoint, hardcoded stale catalog or fake success.
- Do not copy proprietary dashboard UI. Use original Material-based interface and clear non-affiliation.
- Use source links and revision metadata for presets. No automatic preset application; validate against current supported fields.

## Working method
One vertical feature at a time; implement DTOs/adapters, repository, use case, ViewModel, accessible Compose screen, error states and tests. Use dependency injection and deterministic fake data. Keep domain independent from Android/network types. Document API changes, migration impacts, test evidence and known limitations. Run formatting, lint, unit tests and debug assembly where available; report blocked commands truthfully. Never install or publish automatically or use a real account in CI.

## Definition of done
Acceptance criteria pass, no secrets in diff/logs, state isolation and error cases tested, UI supports dark mode and large fonts, strings externalized, behavior documented. Do not claim production readiness based only on compilation.
