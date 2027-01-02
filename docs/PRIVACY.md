# Privacy specification

Account and profile selection uses the Internet permission to reach the official NextDNS API over HTTPS. There are no runtime permissions. Android Auto Backup is disabled, extraction rules exclude app storage from cloud backup and device transfer, and the network policy blocks cleartext traffic.

API key input is masked and excluded from saved UI state. A successful profile-list response is required before storing ciphertext in the app-private no-backup directory. The local account label, timestamps, active account, and selected profile ID are stored as app-private metadata. Profile names and roles stay in memory. The client discards raw error details, does not log requests, and does not follow redirects.

Profile Details holds the fetched configuration in memory while the screen is open. The read mapper excludes setup and linked IP tokens, unrecognized fields, and fingerprints. Configuration values are never written to the account registry, logs, or test reports.

Delete and leave reviews use the same sanitized mapper for a temporary in-memory snapshot. Closing the review or finishing the action releases the snapshot. The four profile actions add no credential, configuration, or history export.

DNS Companion does not operate a backend, ads, analytics/telemetry, user tracking or remote crash reporting. NextDNS remains the remote DNS provider; the app's requests go to the official API using the user's supplied key. Public preset version checks/access are separate unauthenticated requests to the project repository; they may reveal normal network metadata to its host. Make version checks manual by default (proposed) to minimize traffic.

| Data | Purpose | Handling |
|---|---|---|
| API key | authenticate | Keystore-backed encrypted app-private storage; never exported |
| Account label/profile ID/role | selection | local metadata; scoped per account |
| Configuration and backups | preview/restore | encrypted private snapshots; explicit export warning; no keys/tokens |
| DNS logs/analytics | user view | in memory only by default; user-initiated CSV export |
| Membership emails, IPs, device names | display | avoid persistence and diagnostics |
| Local preferences | UI | DataStore, no advertising ID |

Private DNS status reads the active Android link through the normal `ACCESS_NETWORK_STATE` permission. It sends no probe and stores no network information. Saved Logs filters store only the status and device ID chosen by the user in private preferences scoped by account and profile. Removing a local account also removes its saved filter entries.

No background log polling. App may use Internet permission and open system settings/file picker via intents. No contacts, broad storage, location, VPN or device admin permissions. Export through Storage Access Framework, user selects path; warn exported files are outside application protection. Remove account after confirmation clears associated local secret/cache/snapshots; remote profile untouched. Provide clear-all-local-data option with review. No browser histories in crash reports; no automatic upload to maintainers. Remote provider processing remains governed by NextDNS policies; never imply app changes retention unless user changes profile settings. See [Security](../SECURITY.md).
