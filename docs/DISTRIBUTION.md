# Distribution and releases

Approved: GitHub Releases and F-Droid. App free, source GPL-3.0. Distribution is not yet configured; no repository or package availability verified.

## GitHub
Create project repository after user chooses namespace. Add canonical license, attribution/third-party notices, source, contributor/security docs and issue templates. Tag SemVer release, maintain changelog and supported API version/date, publish signed APK and SHA-256 checksum with matching source. Keep keystore/release signing secrets offline or protected CI; never commit. Verify clean build, upgrade and installation. Decide package ID and signing-key continuity before first release; users require compatible signatures for upgrades.

## F-Droid readiness
Use FOSS dependencies and clean source build; no proprietary service dependency or tracking. Document build steps, tag and versionCode monotonicity, metadata, license, screenshots and description; consult current F-Droid inclusion/reproducible-build guidance before submission. F-Droid may sign independently; clearly explain signing compatibility if distributing alternative APKs. No claim of automatic acceptance or identical binary until verified.

## Licensing and branding
GPL-3.0 chosen for original code; preserve dependency licenses and separately verify preset source licenses and attributions (Khanh repository labels CC BY 4.0). Add original visual assets only, not the official NextDNS logo/UI without permission. App listing: "Independent manager for NextDNS" and non-affiliation disclaimer. Verify DNS Companion name/package availability before publication.

## Release checklist
All feature/test gates met; privacy statement and data-handling disclosure accurate; SDK target current; version and tag consistent; source and notices included; no credentials in repository/APK; signature/checksum verified; known API limitations and partial rollback caveats visible. GitHub and F-Droid submissions require maintainer approval.
