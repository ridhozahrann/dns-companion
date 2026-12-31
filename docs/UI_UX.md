# Mobile UI / UX

## App flow
Launch -> onboarding with independent-app disclosure -> add API key (masked, link to official account page) -> validate via profile list -> select profile -> Home. Multi-account switcher shows display label and role; never key. Empty account/profile states guide creation if authorized. Global profile selector retained across tabs, with stale-response protection.

In the first account increment, the Accounts screen shows saved labels and the active account. Its profile choices include each profile's role and ID to disambiguate duplicate or unnamed profiles. Selection is explicit and retained per account. The active choice applies inside DNS Companion.

**Config** loads the active profile's configuration and shows the account, role, and fetch time. Expand sections to inspect the settings and edit supported fields when the role allows it. An omitted value displays as “Not provided,” while an empty collection displays “No entries.” Refresh obtains a new server response.

**Create profile** applies to the selected account. Select a profile to see the actions permitted by its role. Delete and leave use distinct confirmation copy with the account, profile, and consequence. The destructive confirmation becomes available only after the snapshot is fetched. A result that cannot be verified asks the user to refresh and review the current list.

**Remove account** sits inside the Accounts section, separate from remote profile actions, and asks for explicit confirmation. It states that only the saved API key and local profile selection are removed from the device, leaving the NextDNS account and profiles unchanged.

From the active profile, **Private DNS setup** opens the manual Android Private DNS guidance screen with the `<profileId>.dns.nextdns.io` hostname, copy action, resolver addresses, Android Settings shortcut, and clear disclosure that OS connection state cannot be verified from the API alone.

| Bottom tab | Main content | Secondary routes |
|---|---|---|
| Home | Hero welcome card (when empty) or active profile banner, cached 24h query overview KPIs (distinct error + retry vs "No data"), 2×2 quick actions (deep-linking Presets & Snapshots) | Add account, Accounts & profiles, Private DNS setup |
| Config | Profile banner and grouped category hub (Security, Privacy, Parental, Allowlist, Denylist, Rewrites, Settings) with live summary subtitles | Dedicated category detail view (monospace domains/rewrites, switches, FlowRow), editors, catalog picker, schedule |
| Analytics | Time-range filter chips, dimension picker, status KPI summary cards, and proportional breakdown bars with tabular counts | Cursor paging where available |
| Logs | Rounded search field (IME search + clear), status filter chips, prominent live feed toggle, semantic status-pill log cards, local timestamps, CSV export, reviewed clear action | Tap-to-open query detail bottom sheet with quick Allow/Deny confirmation |
| More | Grouped cards for Manage (Accounts & profiles, Private DNS setup), Profile tools (Sharing, Presets, Snapshots, Compare, Bulk edits), and App (About, Clear all local data) | Each tool's workflow |

The five Material 3 tabs share one active account and profile. Config, Analytics, and Logs offer a profile selection shortcut and show an empty state until a profile is selected. Analytics preserves the time bounds during paging. Logs preserves the applied filters and end time during paging. The separate live feed shows incoming entries while the Logs tab is visible and the app is in the foreground.

## Required screen anatomy
Settings rows: label, concise effect, switch/current value, inline pending/error state. High-risk actions show review sheet or full-screen diff. Preset cards show title/source/version/variant and skipped fields, not decorative badges. Logs detail shows only available fields; user can select domain rule after warning. Analytics charts label units and period; no fabricated metrics or zero for missing data.
Compare: changed-only toggle, side-by-side values where space permits, stacked values on compact phone; explicit selection for copy. Bulk: targets with account+profile+role, planned operation, skipped reason; progress and final summary. Backup import: file picker, validate, preview, target, apply. Setup: resolver values, copy, open OS settings where compatible, fallback manual instructions; do not claim connection.

## Feedback
Refresh after mutation. Inline retry for reads; ambiguous write status remains unresolved until read-back. Confirm irreversible actions with concrete consequence. Avoid repeated alert dialogs. Do not require color alone. Native back behavior and restored nonsecret state. Handle process death with no automatic continuation of mutations. On account switch cancel old stream and clear visible sensitive data. Accessibility: TalkBack semantics, 48dp minimum touch targets, horizontal scroll alternative, contrast, scalable text, chart text summaries.
