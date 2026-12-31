# Security policy

## Threat model
Assets: API keys, Linked IP tokens, membership emails, profile IDs, domain lists, browsing logs, device names, IP addresses, backup files. Threats: stolen device, accidental log/backup disclosure, malicious preset, account crossover, unauthorized mutation, network attacker, compromised dependency and stale server state.

## Mandatory controls
- Store each key encrypted with a per-install Android Keystore-backed AES-GCM key; store only ciphertext and random nonces in app-private storage. Never place plaintext secrets in Room, DataStore, saved state or clipboard except deliberate short-lived key-entry interaction. Handle invalidated/lost keys by re-authentication.
- HTTPS only; platform certificate validation; no permissive trust manager. API client only sends X-Api-Key to api.nextdns.io; separate unauthenticated client for GitHub/catalog URLs, and for redirected log downloads. Validate redirect destinations and never forward auth to another origin.
- Disable cleartext traffic. Exclude credentials, databases containing private snapshots and logs from Android Auto Backup/device transfer. Test backup rules.
- Redact headers, emails, linked updateToken, URL query tokens, DNS history and response payloads in diagnostics. Debug logging must be sanitized as well. No crash uploader.
- Verify identity and role on each mutation; serialize local profile writes, re-fetch before destructive changes, detect conflicts and verify result. No secrets in exported configuration files.
- Treat imported presets and remote metadata as untrusted: allowlisted schema, bounds, no executable content, no arbitrary URLs or writes, no automatic application.
- Disconnecting an account removes its local ciphertext and private caches after confirmation. Cancel active requests first; preserve explicitly exported files outside app storage.
- Clipboard only through explicit user action for setup values; do not promise no exposure to other apps.

## Reporting
Use a private security advisory on the project repository when available; do not publish credentials or private browsing data. Until a repository/contact exists, report privately to maintainers. Acknowledge, reproduce with synthetic data, fix, regression test, coordinate disclosure. No guarantee of response SLA has been established.

See [Privacy](docs/PRIVACY.md) and [Testing](docs/TESTING.md).
