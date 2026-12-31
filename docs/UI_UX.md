# Mobile UI / UX

## App flow
Launch -> onboarding with independent-app disclosure -> add API key (masked, link to official account page) -> validate via profile list -> select profile -> Home. Multi-account switcher shows display label and role; never key. Empty account/profile states guide creation if authorized. Global profile selector retained across tabs, with stale-response protection.

In the first account increment, the Accounts screen shows saved labels and the active account. Its profile choices include each profile's role and ID to disambiguate duplicate or unnamed profiles. Selection is explicit and retained per account. The active choice applies inside DNS Companion.

From the active selection, **Profile details** opens a read-only screen with account, role, and fetch time. Expand configuration sections to inspect their details. An omitted value displays as “Not provided,” while an empty collection displays “No entries.” Refresh obtains a new server response.

**Create profile** applies to the selected account. Select a profile to see the actions permitted by its role. Delete and leave use distinct confirmation copy with the account, profile, and consequence. The destructive confirmation becomes available only after the snapshot is fetched. A result that cannot be verified asks the user to refresh and review the current list.

**Remove account** sits inside the Accounts section, separate from remote profile actions, and asks for explicit confirmation. It states that only the saved API key and local profile selection are removed from the device, leaving the NextDNS account and profiles unchanged.

From the active profile, **Private DNS setup** opens the manual Android Private DNS guidance screen with the `<profileId>.dns.nextdns.io` hostname, copy action, resolver addresses, Android Settings shortcut, and clear disclosure that OS connection state cannot be verified from the API alone.

| Bottom tab | Main content | Secondary routes |
|---|---|---|
| Home | Selected profile, role, refresh timestamp, query overview if available, setup and configuration shortcuts | profile switch/account management, details |
| Config | Security, Privacy, Parental, Allowlist/Denylist, Rewrites, Settings | category editors, catalog picker, schedule |
| Analytics | range selector, totals/trends and breakdowns | device/domain/reason etc. details |
| Logs | Search/status/device filter and paged entries; foreground live mode | details, allow/deny review, export/clear |
| More | Profiles, Sharing, Presets, Backups, Compare, Bulk, Setup, Accounts, App settings, About | each tool's workflow |

The table describes the target navigation. The current app starts in Accounts, opens profile tools from Profile details, and uses dialogs for flows such as presets, logs, and sharing. It uses a Material 3 theme with dynamic color and light/dark fallback palettes. The five-tab navigation remains a design item for a later iteration.

## Required screen anatomy
Settings rows: label, concise effect, switch/current value, inline pending/error state. High-risk actions show review sheet or full-screen diff. Preset cards show title/source/version/variant and skipped fields, not decorative badges. Logs detail shows only available fields; user can select domain rule after warning. Analytics charts label units and period; no fabricated metrics or zero for missing data.
Compare: changed-only toggle, side-by-side values where space permits, stacked values on compact phone; explicit selection for copy. Bulk: targets with account+profile+role, planned operation, skipped reason; progress and final summary. Backup import: file picker, validate, preview, target, apply. Setup: resolver values, copy, open OS settings where compatible, fallback manual instructions; do not claim connection.

## Feedback
Refresh after mutation. Inline retry for reads; ambiguous write status remains unresolved until read-back. Confirm irreversible actions with concrete consequence. Avoid repeated alert dialogs. Do not require color alone. Native back behavior and restored nonsecret state. Handle process death with no automatic continuation of mutations. On account switch cancel old stream and clear visible sensitive data. Accessibility: TalkBack semantics, 48dp minimum touch targets, horizontal scroll alternative, contrast, scalable text, chart text summaries.
