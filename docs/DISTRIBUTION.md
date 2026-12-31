# Distribution and releases

Approved channels are GitHub Releases and F-Droid. The app is free and the source is GPL-3.0. Development currently takes place in the private GitHub repository. App name and package availability remain subject to release review.

## GitHub
Keep routine debug builds in GitHub Actions artifacts with 14-day retention. Reserve GitHub Releases for maintainer-approved versioned milestones. For each release, tag the matching source, maintain release notes and the supported API revision, and attach a signed APK and SHA-256 checksum. Keep release signing secrets offline or in protected CI. Verify a clean build, installation, and upgrade. Confirm the package ID and signing-key continuity before the first release.

The maintainer approved version 0.2.0 for the private GitHub repository under the DNS Companion name and existing `org.dnscompanion.app` application ID. For this release, use GitHub's emulator checks and verify the release APK's signature, manifest version, and checksum. The maintainer deferred live NextDNS, manual accessibility, and installation and upgrade checks. Public distribution and F-Droid submission remain separate decisions.

## F-Droid readiness
Use FOSS dependencies and clean source build; no proprietary service dependency or tracking. `dependenciesInfo` is disabled (`includeInApk = false`, `includeInBundle = false`) in `app/build.gradle.kts` for reproducible builds. Release signing reads `RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` only when all four are set, so F-Droid can build an unsigned APK cleanly from source. Use the manual **Manual release build** workflow (`.github/workflows/release.yml`, `workflow_dispatch` only) to produce a release APK and `SHA256SUMS.txt` artifact without auto-publishing. Document build steps, tag and versionCode monotonicity, metadata, license, screenshots and description; consult current F-Droid inclusion/reproducible-build guidance before submission. F-Droid may sign independently; clearly explain signing compatibility if distributing alternative APKs. No claim of automatic acceptance or identical binary until verified.

## Licensing and branding
Original application code is GPL-3.0-only. Preserve dependency licenses and the upstream attribution and license metadata for bundled preset references. The pinned Yokoffing guide uses GNU GPL v3.0 and the pinned Khanh guide uses CC BY 4.0. [Preset attribution and pinned licenses](PRESETS.md#bundled-attribution). Use original visuals and retain the NextDNS non-affiliation disclosure. Verify DNS Companion name/package availability before publication.

## Release checklist
All feature/test gates met; privacy statement and data-handling disclosure accurate; SDK target current; version and tag consistent; source and notices included; no credentials in repository/APK; signature/checksum verified; known API limitations and partial rollback caveats visible. GitHub and F-Droid submissions require maintainer approval.
