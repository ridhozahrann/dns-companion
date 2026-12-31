# Product requirements
Revision 1.0 | Requirements baseline: user interview | Status: specification

## Vision
DNS Companion helps NextDNS users manage their settings and understand filtering behavior on Android without an additional service holding their credentials. Community presets are optional starting points, not the application's purpose.

## Audience
NextDNS community: beginners who need setup guidance and power users who manage multiple profiles/accounts, families, devices or work/home configurations. Free and open source.

## Goals and priorities
P0: secure multi-account authentication, profile CRUD respecting roles, complete supported configuration, safe mutations, Android Private DNS guidance.
P1: analytics, logs, sharing, compare, backup/restore, presets and bulk editing. All 15 selected feature families are required for first stable release, built incrementally.
P2: quality, localization contributions, F-Droid packaging. No automatic scheduled configuration, VPN/DNS proxy, cloud synchronization, own login service, marketplace or iOS in scope.

## Use cases
- Connect an account with an API key and choose one profile; switch accounts without data leakage.
- Edit a security switch, add a domain or privacy catalog item and verify remote state.
- Select optional community preset or custom import, choose operations, preview exact changes and confirm.
- Examine query statistics and history; inspect a blocked domain then deliberately allow/deny it.
- Compare profiles, copy explicitly selected settings, back up and restore supported configuration.
- Manage members if owner, guide Android setup through system settings.

## Success criteria (release gates)
Every accepted feature ID has tests and a usable screen or workflow; fake API and disposable-profile checks pass; tested cross-account isolation; no credential or query history leak in diagnostics/exports; destructive operations recover or surface clear partial results; TalkBack and large-text navigation; official API beta behavior rechecked; APK reproducibly buildable from documented source as practicable.

## Constraints
NextDNS owns remote state and limits, permissions and retention. A free application does not make NextDNS subscription features free. No claim of complete dashboard parity where APIs are unavailable. No fixed shipping date. Design name subject to availability review.

## Foundation and deferred decisions
The development build uses minimum Android API 28 (Android 9) and target SDK 37. The provisional package ID is `org.dnscompanion.app`. Device coverage, F-Droid requirements, and package availability still require release review. Biometrics may be proposed later. See the [foundation decisions](adr/0001-android-foundation.md).
