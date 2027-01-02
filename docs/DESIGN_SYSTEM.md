# Design system

Hybrid Material 3 Expressive + Proton/Bitwarden header/security + AdGuard/Digital Wellbeing dashboard aesthetic. Original visual identity, not a clone of My NextDNS. Uses Jetpack Compose Material 3 components and Dynamic Color on Android 12+ (`Build.VERSION.SDK_INT >= S`), with cohesive light/dark fallback palettes in `DnsCompanionTheme.kt`.

## Color palette (fallback when Dynamic Color is unavailable)
- **Light:** primary `#285EA8`, primaryContainer `#D7E3FA`, secondary `#4F6078`, secondaryContainer `#D8E3F4`, tertiary `#1F6B5D`, tertiaryContainer `#BCEEE2`, error `#BA1A1A`, errorContainer `#FFDAD6`, background `#F6F8FC`, surfaceContainerLow `#FFFFFF`, surfaceContainer `#EEF2F8`, surfaceContainerHigh `#E6ECF4`, outlineVariant `#C4CAD5`.
- **Dark:** primary `#A8C7FA`, primaryContainer `#1B457E`, secondary `#B7C7DF`, secondaryContainer `#37485F`, tertiary `#8CD5C4`, tertiaryContainer `#005144`, error `#FFB4AB`, errorContainer `#8C1D18`, background `#101318`, surfaceContainerLow `#171B22`, surfaceContainer `#1C212A`, surfaceContainerHigh `#242A34`, outlineVariant `#3C434F`.

## Typography & spacing
System sans via custom `DnsTypography` scale (`headlineMedium` 28sp down to `labelSmall` 11sp). KPI tiles, counts, and timestamps apply tabular numerals via `TextStyle.tabular()` (`fontFeatureSettings = "tnum"`). Endpoints use `FontFamily.Monospace`. 4dp base spacing, 16dp screen margins, 16–20dp rounded cards, 48dp minimum interactive targets.

## Shared components (`DesignComponents.kt`)
- `DashboardSectionCard`: Rounded `20.dp` `surfaceContainerLow` card with subtle hairline `outlineVariant` border (optional `onClick`).
- `TonalIconBadge`: Circular tonal container holding decorative 24dp Material-style stroke vector drawables (`ic_ui_*.xml`).
- `StatusPill`: Rounded capsule combining icon + text (never color alone) for roles and log statuses.
- `ProfileHeaderCard`: Compact profile banner showing active profile name, account label, role badge, optional profile ID, and `Accounts & profiles` switcher button.
- `CompactProfileBar`: Slimmer 1-block profile switcher bar used on `Config`, `Analytics`, and `Logs` to maximize content above the fold.
- `GroupedCardItem`: Material 3 Expressive segmented card (`20.dp` outer corners, `6.dp` inner corners) for settings switch/value lists.
- `QueryDonutChart`: Compose `Canvas` ring chart displaying Blocked / Allowed / Other proportions with centered tabular block-rate percentage alongside accessible text KPIs.
- `FullScreenToolSurface`: Edge-to-edge full-screen `Scaffold` with `TopAppBar` and Back navigation for `More` tools (`Snapshots`, `Presets`, `Compare`, `Bulk edit`, `Sharing`).
- `NumberedStepRow`: Circular tonal step indicator + concise instruction text for onboarding.
- `MetricTile`: KPI card with tabular figures for 24h overview and Analytics status summary.
- `ProportionBarRow`: Digital Wellbeing-inspired horizontal proportion bar paired with label and tabular count.
- `CategoryRowItem`: 60dp+ navigation row with `TonalIconBadge`, title, concise subtitle, and trailing chevron.
- `BackActionButton`, `GroupLabel`, and `EmptyProfilePromptCard`.
- `DnsShieldArtwork` & `MascotMood`: Compose `Canvas` Soft-Gloss Chibi Shield mascot inside tonal radar rings matching the adaptive launcher icon (`HAPPY` welcome, `CALM` all-clear recently blocked, `CURIOUS` empty/search states).

## Motion, icons & accessibility

Orion Store's My Apps and App Details screens informed two patterns used here. Saved filters use compact action chips near the query list. Device Activity has a tonal identity header and one fixed primary action followed by a secondary close action. [Orion Store screenshots](https://github.com/RookieEnough/Orion-Store#screenshots)
Subtle `fadeIn(150ms)` / `fadeOut(120ms)` tab transitions in `NavHost`. Original stroke-based XML vector drawables under `app/src/main/res/drawable/ic_ui_*.xml`. Statuses use icon + text, never color alone. Never fabricate `0` for missing analytics data. Dark mode, landscape, TalkBack headings/live regions, and 200% font scale are covered by instrumentation tests.
