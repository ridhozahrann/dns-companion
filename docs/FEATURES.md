# Functional requirements and acceptance criteria

All 15 families selected in interview. Local features orchestrate public API operations without a new backend. M = hybrid mutation (simple single item immediately with verified server result; sensitive/batch via review). O/E/V = owner/editor/viewer. Read access depends on endpoint and current role.

| ID | Feature | Required behavior | Acceptance criteria |
|---|---|---|---|
| F01 | Profiles | List by account, create, rename (O), delete (O), leave (E/V), choose active profile; multi-account add/remove and validate | Correct roles and account isolation; duplicate names handled; delete/leave confirm explicitly |
| F02 | Security | All currently documented writable protection booleans; legacy/preview explanations | Toggle sends only intended field; re-read; deprecated ignored fields not editable |
| F03 | Privacy | Tracker/affiliate switches, blocklist and native catalogs, add/remove selected IDs | Unknown IDs displayed safely; selection changes preserve others; page handles unavailable catalog |
| F04 | Parental | SafeSearch, restricted YouTube, bypass rules, services/categories, weekly recreation schedule | Validate timezone and half-hour intervals; show full replacement and clearing effects |
| F05 | Domain lists | Search, add/edit active state/remove, bulk import, explicit replacement | Normalize Punycode; allowlist precedence explained; limits checked; duplicates handled |
| F06 | DNS rewrites | List/add/delete, edit via add/remove plan if needed | Validate host/type/content; detect conflicts; show non-atomic edit and failures |
| F07 | Settings | Logging/privacy/location/retention, performance, block page, BAV, Web3, CSAM | Settings scope mapped; storage location warning; no fabricated fields |
| F08 | Analytics | Time range, status series, domains, reasons, devices, IPs, protocols, IP versions, encryption, query types, DNSSEC, destinations | Counts from official responses; no data vs zero distinction; pagination/window consistent |
| F09 | Logs | History, search/filter, details, optional live stream, export CSV and clear where allowed | Pagination, bounded in-memory stream, privacy omissions respected; clear irreversible confirmation |
| F10 | Presets | Yokoffing/Khanh variants, custom, JSON import/export, versions, preview, rollback | Validate source revision, fields and IDs; no silent overwrite, no auto-apply |
| F11 | Backup/restore | Local versioned snapshots, export/import without secrets, preview restoration | Only supported configuration; redact tokens; show partial restore and portability limits |
| F12 | Compare | Side-by-side normalized settings, list additions/removals and missing fields | No writes on compare; copy selected fields goes through preview |
| F13 | Setup | Read resolver details, provide verified Private DNS hostname guidance, copy and open Android settings | User must configure OS manually; never claim OS connection solely from API response |
| F14 | Sharing | Owner lists/invites/modifies/revokes membership; pending status | Viewers/editors cannot manage; role rechecked; email encoded; revoke confirmed |
| F15 | Bulk editing | Multi-profile and explicit account scoped selection, same operation across targets | Preflight each target, per-target snapshots, progress/cancel, report success/failure separately |

## Global state
Loading, empty, content, stale/offline, rate limited, no permission, invalid auth, API changed, conflict, operation pending and partial failure. Viewer sees read-only controls with explanation. Do not cache logs to persistent storage by default. API settings must remain authoritative; refresh on returning to profile.

F01 validates keys with the documented profile list before saving, presents profiles by account with their roles, and remembers an explicitly selected profile per account. A connected account can create its own profiles. Owner-only rename and delete and editor/viewer leave are available for the active profile. Delete and leave use an explicit confirmation with a sanitized configuration snapshot held during the review. The app verifies remote outcomes through a fresh list and clears only the corresponding local selection after verified removal. Local account removal is separate.

## High-risk actions
Profile delete/leave, log clear, sharing changes, full list/schedule replacement, logging location change, rewrites, preset/restore/bulk. Require an explicit action review and confirm; show consequences and no rollback where unavailable. Simple switch edits can show progress and revert optimistic display on error; successful state must be server verified. Local edits never silently queue while offline. See [API](API.md) and [Testing](TESTING.md).
