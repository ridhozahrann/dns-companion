# Architecture

## System boundary
Android app -> HTTPS -> official NextDNS API. Separate unauthenticated HTTPS client -> pinned/versioned community preset manifest hosted in project repository. No application server, cloud account, VPN or device DNS manipulation.

```mermaid
flowchart TD
  UI[Compose screens] --> VM[ViewModels and StateFlow]
  VM --> UC[Use cases / mutation coordinator]
  UC --> R[Repositories]
  R --> N[NextDNS API client]
  R --> DB[Room: snapshots and metadata]
  R --> K[Keystore encrypted credentials]
  R --> P[Preset client]
  N --> API[NextDNS API]
  P --> GH[Public preset releases]
```

## Proposed modules
:app (navigation/DI); :core:model, :core:network, :core:database, :core:security, :core:designsystem, :core:testing; feature modules accounts, profiles, configuration, analytics, logs, presets, backups, compare, setup, sharing, bulk. Start small; split when useful, prevent circular dependencies. Domain models/use cases depend on interfaces, never Compose/Retrofit/Room. Data adapters map DTOs to domain and preserve unknown response fields separately from supported mutations.

## Identity and concurrency
Use an immutable AccountId (local UUID) for account-wide operations and an AccountId + ProfileId pair for profile operations, caches, and navigation. Look up the account credential immediately before the HTTP request and constrain authentication to its approved destination. Cancel on account switch, tag responses with scope, and ignore stale completions. Use per-profile mutexes with sequential writes, bounded cross-profile concurrency (initially 2), and a shared rate budget. Keep blocking I/O off the UI thread and use structured coroutines with lifecycle-aware collectors.

Application-scoped constructor injection supplies the OkHttp adapter for the documented list and detail reads. It attaches the credential per request to a fixed HTTPS destination. The ViewModel cancels in-flight list loads on switch and discards responses outside the active account. Profile lists live in memory, and a saved selection becomes active in the UI only when the selected ID is present in a fresh list.

The detail repository checks the active account and selection before opening the key and again after receiving the response. The route collects one scoped read while visible and starts fresh on open or refresh. Results are held in memory. This increment adds no local schema or migration.

The five primary routes observe the same account and profile selection. Profile content is keyed by the account and profile pair. Leaving a tab discards its in-memory results and cancels reads scoped to that content. The log stream also stops when its screen lifecycle stops.

Profile management serializes writes through the application-scoped repository. For delete or leave, the review holds a sanitized configuration snapshot in memory. A fresh configuration and profile list are checked at confirmation. Changed data or roles require a fresh review. The server cannot make the role check and DELETE atomic. A follow-up account list verifies the observed state; selection cleanup is conditional on the same account and profile. This adds no schema migration or general-purpose snapshot storage.

## Mutation
1. Resolve identity, role, supported fields and latest snapshot.
2. Validate and generate semantic diff; capture sanitized pre-change snapshot for risky operations.
3. Review as required; re-read before sending; if data changed require renewed review.
4. Execute minimal operations with per-step outcomes. 200 errors are failures; network timeout is indeterminate.
5. Verify via GET; reconcile ambiguous or partial changes; only compensate operations known applied and only after user review if conflict.
6. Record sanitized local outcome and timestamp. No server transaction or unconditional rollback assumed.

## Read data
Configuration cache optional, encrypted at rest for private content; mark stale and timestamp. No persisted browsing logs or analytics by default. Logs stream in foreground only; cancel on leaving screen, reconnect with cursor and backoff; use bounded buffer. Catalog cache independent of accounts unless API requires authenticated requests. No endpoint hosts sourced from imports.

## Offline
Read cached non-secret metadata/config only if available; clearly stale. Do not queue edits for later silent application. Export/import and local compare work offline against known snapshots with stale label.
