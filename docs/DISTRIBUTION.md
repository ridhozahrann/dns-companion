# Distribution and releases

Approved channels are GitHub Releases and F-Droid. The app is free and the source is GPL-3.0. Development currently takes place in the private GitHub repository. App name and package availability remain subject to release review.

## GitHub
Keep routine debug builds in GitHub Actions artifacts with 14-day retention. Reserve GitHub Releases for maintainer-approved versioned milestones. For each release, tag the matching source, maintain release notes and the supported API revision, and attach a signed APK and SHA-256 checksum. Keep release signing secrets offline or in protected CI. Verify a clean build, installation, and upgrade. Confirm the package ID and signing-key continuity before the first release.

## F-Droid readiness
Use FOSS dependencies and clean source build; no proprietary service dependency or tracking. Document build steps, tag and versionCode monotonicity, metadata, license, screenshots and description; consult current F-Droid inclusion/reproducible-build guidance before submission. F-Droid may sign independently; clearly explain signing compatibility if distributing alternative APKs. No claim of automatic acceptance or identical binary until verified.

## Licensing and branding
GPL-3.0 chosen for original code; preserve dependency licenses and separately verify preset source licenses and attributions (Khanh repository labels CC BY 4.0). Add original visual assets only, not the official NextDNS logo/UI without permission. App listing: "Independent manager for NextDNS" and non-affiliation disclaimer. Verify DNS Companion name/package availability before publication.

## Release checklist
All feature/test gates met; privacy statement and data-handling disclosure accurate; SDK target current; version and tag consistent; source and notices included; no credentials in repository/APK; signature/checksum verified; known API limitations and partial rollback caveats visible. GitHub and F-Droid submissions require maintainer approval.
