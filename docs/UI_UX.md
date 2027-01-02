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
| Home | Hero welcome card with shield artwork (when empty) or active profile banner + health chips, animated donut 24h overview & `Recently blocked` cards (2-column ≥ 600dp), `Top blocking reasons`, 2×2 quick actions, pull-to-refresh | Add account (3-step), Accounts & profiles, Quick profile switcher sheet (with local profile color tag picker), Private DNS setup |
| Config | Compact profile bar, global `Search settings` input, and grouped category hub with live summaries and animated detail transitions | Dedicated category detail view (`All settings`/`Enabled only` filter chip, grouped cards, descriptions, preview badges, Allowlist/Denylist conflict pills, Undo snackbar on disable/remove, URL paste, root hints, auto-resetting Copy), editors, catalog picker, schedule |
| Analytics | Compact profile bar, time-range chips, dimension & device filter menus, animated donut KPI summary card, proportional bars, pull-to-refresh, empty artwork | Cursor paging where available |
| Logs | Compact profile bar, rounded search field (IME search + clear, auto-dismiss keyboard on scroll), status chips, device filter, live feed toggle (also via shortcut), semantic status-pill cards, local timestamps, CSV export, reviewed clear, floating `Back to top` / `New entries` pill, empty artwork | Tap-to-open query detail bottom sheet with Copy domain, Filter by domain, and inline Allow/Deny confirmation |
| More | Grouped cards for Manage (Accounts & profiles, Private DNS setup), Profile tools (Sharing, Presets, Snapshots, Compare, Bulk edits — full-screen surfaces), and App (Appearance sheet, About, Clear all local data) | Each tool's workflow, Appearance sheet (System/Light/Dark, AMOLED, Dynamic Color) |

The five Material 3 tabs share one active account and profile. Config, Analytics, and Logs offer a profile selection shortcut and show an empty state until a profile is selected. Analytics preserves the time bounds during paging. Logs preserves the applied filters and end time during paging. The separate live feed shows incoming entries while the Logs tab is visible and the app is in the foreground.

## Required screen anatomy

Config search results show their category and current value. Selecting a result opens the relevant control in its category, with a path back to the full category. Bulk preset review shows per-profile changes, matches, and skips. The existing Yokoffing and Khanh source and license links remain in individual preset reviews.

Setup follows copy hostname, open Android Settings, and check status. It refreshes the active network's reported hostname when the screen resumes. Optional resolver addresses are in an expandable advanced section.

Select a device in Analytics or Logs to open a last-24-hours summary with top domains and recent blocks. Its history shortcut keeps the device and profile and opens the same window in Logs. Logs saves explicit status and device favorites per profile. Wide layouts keep the query list and details visible together. Compact layouts and large fonts use the detail sheet.

**Blocked queries over time** uses the current Analytics time range and device. Select a bar with blocked queries to open Logs for that interval and the same profile and device. Logs displays the time window and retains it during refresh and paging. **Reset filters** clears the time window.

Tap a query under **Recently blocked** to open its detail on Home. The domain is the heading. The result, readable rule names, and matched domain appear before diagnostic metadata when available. **View related queries** opens blocked history scoped to that account, profile, and domain. Logs distinguishes filtered empty results from empty history and offers a retry or filter reset when applicable.
Settings rows: label, concise effect, switch/current value, inline pending/error state. High-risk actions show review sheet or full-screen diff. Preset cards show title/source/version/variant and skipped fields, not decorative badges. Logs detail shows only available fields; user can select domain rule after warning. Analytics charts label units and period; no fabricated metrics or zero for missing data.
Compare: changed-only toggle, side-by-side values where space permits, stacked values on compact phone; explicit selection for copy. Bulk: targets with account+profile+role, planned operation, skipped reason; progress and final summary. Backup import: file picker, validate, preview, target, apply. Setup: resolver values, copy, open OS settings where compatible, fallback manual instructions; do not claim connection.

## Feedback
Refresh after mutation. Inline retry for reads; ambiguous write status remains unresolved until read-back. Confirm irreversible actions with concrete consequence. Global `SnackbarHost` confirms copy, quick allow, CSV export, clear, and domain disable/remove Undo actions without shifting layout. Domain list `Copy` resets cleanly after 1.5s. Avoid repeated alert dialogs. Do not require color alone. Native back behavior and restored nonsecret state. Handle process death with no automatic continuation of mutations. On account switch cancel old stream and clear visible sensitive data. App shortcuts and Quick Settings tile open `Recently blocked` or `Live logs` without background VPN services. Accessibility: TalkBack semantics, 48dp minimum touch targets, horizontal scroll alternative, contrast, scalable text, chart text summaries.
