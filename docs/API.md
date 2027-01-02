# NextDNS API contract (verified documentation, 2026-12-31)
Base https://api.nextdns.io; header X-Api-Key. Official API is beta. These are integration requirements, not a live-tested client.

The account increment uses `GET /profiles` to validate keys and list accessible profiles. Profile Details uses `GET /profiles/{profile}` with the active account's key and the opaque profile ID encoded as a single path segment. Both reads inspect HTTP status and the `errors` envelope, use the fixed official HTTPS host, and disallow redirects. A detail response must carry the requested profile ID. The read mapper extracts documented configuration fields and drops the entire `setup` block, including any account-specific update token, before passing data to the app. Source checked on 2026-12-31. [List profiles](https://docs.nextdns.io/api-reference/profiles/list) · [Get a profile](https://docs.nextdns.io/api-reference/profiles/get) · [Responses and pagination](https://docs.nextdns.io/api-reference/responses).

## Profile routes
Prefix P = /profiles/{profile}; path components URL-encoded. All JSON reads use data envelope unless documented otherwise. For requests that change state, inspect errors even when HTTP 200.

| Method/path | Purpose |
|---|---|
| GET /profiles | list accessible profiles and roles |
| POST /profiles | create; use documented supported profile fields |
| GET P | read full configuration |
| PATCH P | partial scalar/nested settings; arrays and recreation schedule replace |
| DELETE P | owner deletes; editor/viewer leaves |
| GET P/setup, P/setup/linkedIp | resolver and linked IP metadata; redact updateToken |
| PATCH P/setup or P/setup/linkedIp | change linkedIp.ddns only; IPv4 validation; separate explicit review |
| GET/PATCH P/security | writable booleans below |
| GET/PATCH P/privacy | tracker/affiliate settings |
| GET/PATCH P/parentalControl | booleans and recreation schedule |
| GET/PATCH P/settings, P/settings/logs, P/settings/logs/drop, P/settings/performance, P/settings/blockPage | supported section settings |
| GET /privacy/blocklists, /privacy/natives, /parentalControl/services, /parentalControl/categories | discover available IDs; no hardcoded inventory |
| GET/POST/PUT P/{catalog-path} | read/add/replace selections (path from previous row) |
| DELETE P/{catalog-path}/{id} | remove selection |
| PATCH P/parentalControl/{services or categories}/{id} | send both active and recreation booleans |
| GET/POST/PUT P/{allowlist or denylist} | read/add/replace domains |
| PATCH/DELETE P/{allowlist or denylist}/{id} | toggle / remove entry |
| GET/POST P/rewrites; DELETE P/rewrites/{rewriteId} | list/add/delete; create returns ID; do not invent PATCH |
| GET/POST P/access; PATCH/DELETE P/access/{email} | owner only: list/invite/change/revoke |
| GET P/analytics/{dimension} | aggregated query data |
| GET P/logs; GET P/logs/stream; GET P/logs/download; DELETE P/logs | history/stream/export/clear |

### Phase 1 profile writes

Create sends only `name` to `POST /profiles` and leaves defaults to NextDNS. Rename sends only `name` to `PATCH /profiles/{profile}`. Names are optional, with JSON `null` for an unnamed profile. The API calls create with the account key, so a role on an existing profile is irrelevant. Duplicate names are scoped to owned profiles, including the documented HTTP 200 `duplicate` error. The new profile's returned ID is required for a verified create.

Delete and leave both use `DELETE /profiles/{profile}` with no payload. They differ by the server's effective role. The app verifies the target and sanitized configuration before sending and rechecks the role immediately before the request. The documented API provides no atomic role precondition, so a role change between the check and the request remains a race. Both actions end with a fresh account list. Presence or absence in the account verifies observed state and does not imply the ability to restore a deleted profile.

The client suppresses transport replays for all three write methods. A timeout or other ambiguous response leads to one list read for reconciliation. It never automatically repeats the mutation. Source checked on 2026-12-31. [Create a profile](https://docs.nextdns.io/api-reference/profiles/create) · [Update a profile](https://docs.nextdns.io/api-reference/profiles/update) · [Delete or leave a profile](https://docs.nextdns.io/api-reference/profiles/delete).

### Phase 2 security writes (F02)

Security toggles send a single documented boolean key to `PATCH /profiles/{profile}/security` with `SingleAttemptBody` and `acceptNoContent = true`. Legacy ignored fields (`googleSafeBrowsing`, `idnHomographs`, `typosquatting`, `dga`, `tlds`) and `csam` are excluded. After a `204` or an ambiguous transport error, the repository performs one `GET /profiles/{profile}` read to verify the resulting boolean without replaying the `PATCH`. Viewers cannot initiate writes; an `insufficientRole` (`403` or HTTP 200 error envelope) triggers a profile list refresh.

### Phase 2 privacy writes and catalogs (F03)

Privacy toggles send a single documented boolean (`disguisedTrackers`, `rotatingAdDomains`, `allowAffiliate`) to `PATCH /profiles/{profile}/privacy`. Available blocklist and native protection IDs are fetched dynamically from `GET /privacy/blocklists` and `GET /privacy/natives` with no hardcoded catalog. Individual entries are added via `POST /profiles/{profile}/privacy/{blocklists|natives}` (`{"id":"..."}`, mapping HTTP 200 `duplicate` to `DUPLICATE_ENTRY`) and removed via `DELETE /profiles/{profile}/privacy/{blocklists|natives}/{id}` so other selections are preserved. Ambiguous write failures trigger a single `GET /profiles/{profile}` reconciliation read without replaying the mutation.

### Phase 2 parental controls and recreation schedule (F04)

Parental toggles send a single boolean (`safeSearch`, `youtubeRestrictedMode`, `blockBypass`) to `PATCH /profiles/{profile}/parentalControl`. Available services and categories are loaded dynamically from `GET /parentalControl/services` and `GET /parentalControl/categories`. Rules are added via `POST` (`{"id","active","recreation"}`), updated via `PATCH /{id}` sending **both** `active` and `recreation`, and removed via `DELETE /{id}`. Recreation schedule updates validate an IANA timezone and half-hour `HH:MM:SS` intervals (`24:00:00` midnight end allowed) before replacing `recreation` via `PATCH /profiles/{profile}/parentalControl`; an empty `times` object clears the schedule and resets recreation flags. All writes use `SingleAttemptBody` and reconcile via `GET /profiles/{profile}` without replay.

### Phase 2 domain lists, rewrites, settings, and setup (F05–F07, F13)

- **F05 Domain lists:** `POST /profiles/{profile}/{allowlist|denylist}` (`{"id","active"}`, HTTP 200 `duplicate` → `DUPLICATE_ENTRY`), `PATCH /{domain}` (`{"active"}`), `DELETE /{domain}`, and `PUT` full-array replacement (UTF-8 body verified `<= 1 MiB`, entries `<= 5000`). Domain IDs are normalized via `IDN.toASCII` (Punycode) and lowercased ASCII; bare TLDs are allowed, wildcards and leading/trailing dots are rejected.
- **F06 DNS rewrites:** `POST /profiles/{profile}/rewrites` (`{"name","content"}`, returning `id`) and `DELETE /profiles/{profile}/rewrites/{rewriteId}`. Editing is non-atomic (add new, then delete old); partial failures report `added = true, removedOld = false`. Limit 500; simultaneous CNAME and A/AAAA for the same hostname are rejected.
- **F07 Settings:** Boolean toggles route to `PATCH P/settings/logs`, `P/settings/logs/drop`, `P/settings/performance`, `P/settings/blockPage`, or `P/settings` (`bav`, `web3`, `csam`). Log retention validates against the 9 documented second values; log storage location validates `us`/`eu`/`ch` with an explicit history-loss warning before confirmation.
- **F13 Setup:** `GET /profiles/{profile}/setup` maps `ipv4`, `ipv6`, `dnscrypt`, `linkedIp.servers`, and `linkedIp.ddns`, derives `<profileId>.dns.nextdns.io`, and strictly drops `linkedIp.updateToken`.

### Phase 5 observability and sharing (F08, F09, F14)

Logs retain each documented reason's display name alongside its stable ID and render the optional `matched` domain when present. The history request from Home uses the documented status and domain search filters for the selected profile. No additional endpoint is required.

- **F08 Analytics:** `GET /profiles/{profile}/analytics/{dimension}` preserves `null` vs `0` query counts and opaque `meta.pagination.cursor`.
- Device activity uses the existing domains breakdown and blocked log history with a fixed 24-hour window and the selected device ID. Private DNS status reads Android's active link separately from the NextDNS API.
- The blocked trend reads `GET /profiles/{profile}/analytics/status;series` with the breakdown's UTC window and device filter. The returned bucket starts and interval define the bounds for the blocked, raw Logs drill-down. [NextDNS time series](https://docs.nextdns.io/api-reference/analytics/time-series)
- **F09 Logs:** `GET /profiles/{profile}/logs` keeps all privacy-omittable fields nullable and captures `meta.stream.id`. `GET /profiles/{profile}/logs/stream` runs via a cancellable SSE `callbackFlow` into a bounded 500-entry in-memory buffer without deduplicating distinct entries by event ID. `GET /profiles/{profile}/logs/download?redirect=0` fetches the CSV URL via a separate unauthenticated `OkHttpClient` so `X-Api-Key` is never forwarded. `DELETE /profiles/{profile}/logs` requires owner/editor and explicit irreversible confirmation.
- **F14 Sharing:** Owner-only `GET`/`POST`/`PATCH`/`DELETE /profiles/{profile}/access` with URL-encoded email path segments, 50-member limit, role re-read verification, and explicit revoke confirmation.

## Field allowlist
Security: threatIntelligenceFeeds, aiThreatDetection, cryptojacking, dnsRebinding, nrd, newlyActiveDomains, algorithmicallyGeneratedDomains, ddns, freeHostingDomains, tunnelingEndpoints, dataDropServices, residentialHosting, untrustedCertificates, dnsPayloadDelivery, decentralizedWebGateways, highRiskTlds, parking. All boolean. Preview fields labeled. Legacy googleSafeBrowsing/idnHomographs/typosquatting/dga are ignored by server: never write. Manual TLD blocking uses bare TLD in denylist; not legacy security.tlds. CSAM canonical settings.csam, not security.csam.

Privacy: disguisedTrackers, rotatingAdDomains, allowAffiliate; blocklists/natives entries {id}. Parental: safeSearch, youtubeRestrictedMode, blockBypass; services/categories {id,active,recreation}; recreation {timezone,times} using IANA zone and lowercase days with HH:MM:SS on half-hour increments; midnight end allowed; empty times clears schedule and resets recreation flags.

Settings: logs.enabled, logs.drop.ip, logs.drop.domain, logs.retention (3600,21600,86400,604800,2592000,7776000,15552000,31536000,63072000 seconds), logs.location (us/eu/ch; prior location history becomes unavailable); performance.ecs/cacheBoost/cnameFlattening; blockPage.enabled; bav/web3/csam. Do not write setup token or read-only values.

## Payload examples (synthetic)
PATCH P/settings/performance: {"cacheBoost":true}
POST P/denylist: {"id":"example.com","active":true}
POST P/rewrites: {"name":"printer.example.com","content":"192.0.2.10"}
POST P/access: {"email":"tester@example.com","role":"viewer"}
Array replacement: PUT P/allowlist with complete array, not intended additions alone. Never use [] except an explicitly confirmed clear. Domain IDs lowercase ASCII/Punycode, no wildcard/dot prefix; inactive entries count toward 5000/list, max request body 1 MiB. Allowlist takes precedence. Rewrites limit 500, no simultaneous CNAME+address for same host. Sharing limit 50 invitees/members excluding owner.

## Analytics and logs
Dimension paths: status, domains, reasons, devices, ips, protocols, ipVersions, encryption, queryTypes, dnssec, destinations; append ;series except domains. Use fixed from/to, device, limit/cursor/locale as documented per endpoint. Recheck endpoint-specific parameters, interval and response schema. Pagination cursor opaque; null ends finite page.
Logs: from/to, sort, limit 10–1000, cursor, device, status, search (case-sensitive), locale, raw. raw includes individual queries; normal view may group. Use history meta.stream.id for SSE resume, Last-Event-ID precedence. IDs may repeat in same millisecond; avoid dedup by ID alone. Keep bounded foreground buffer and cancel on navigation. CSV download returns 302 by default; redirect=0 returns data.url. Export covers all retained history, not selected filters. Treat the download URL as a bearer secret; use a separate unauthenticated client and never forward the API key off API host. Clear is owner/editor only, removes all history and derived analytics for the whole profile, is irreversible, and prior generated export URLs may remain accessible.

## Error and rate handling
204 = empty success (then verify); 2xx with errors = rejected, e.g. duplicate/conflict/different. 400 validation, 403 authRequired/insufficientRole, 404 missing/no access, 413 oversized, 429 throttle, 5xx transient. Map to typed errors, preserve sanitized code. Unknown/schema mismatch fails closed for writes. Profile shared limit 300 reads and 60 writes/min; subscription/account-wide and streaming/download limits also exist. Honor Retry-After when provided, exponential jitter/backoff, bounded read retry; ambiguous writes require fresh read before retry. Never retry destructive writes blindly.

## Sources
- https://docs.nextdns.io/llms.txt (documentation index)
- https://docs.nextdns.io/api-reference/quickstart
- https://docs.nextdns.io/api-reference/profiles/overview
- https://docs.nextdns.io/api-reference/profiles/list
- https://docs.nextdns.io/api-reference/profiles/get
- https://docs.nextdns.io/api-reference/profiles/settings
- https://docs.nextdns.io/api-reference/profiles/update
- https://docs.nextdns.io/api-reference/profiles/domain-lists
- https://docs.nextdns.io/api-reference/profiles/rewrites
- https://docs.nextdns.io/api-reference/profiles/sharing
- https://docs.nextdns.io/api-reference/profiles/setup
- https://docs.nextdns.io/api-reference/analytics/overview
- https://docs.nextdns.io/api-reference/logs/list
- https://docs.nextdns.io/api-reference/logs/stream
- https://docs.nextdns.io/api-reference/logs/download
- https://docs.nextdns.io/api-reference/logs/clear
- https://docs.nextdns.io/api-reference/responses

Release gate: confirm exact endpoint schemas against official current docs, then disposable-account smoke tests. Do not assume account management, subscription billing, OS-level current DNS status or dashboard-only options are exposed.
