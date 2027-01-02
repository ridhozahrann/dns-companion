# Preset system

## Approved scope
Optional curated community presets (Yokoffing and Khanh), variants, custom presets, JSON import/export, preview and selective application, version checks and rollback. No community marketplace or automatic scheduled application.

## Bundled attribution

Preset revision `2026.12.2` records the source revision, its author, and its license. The pinned license files were reviewed on 2026-12-31.

| Bundled variants | Upstream author and guide | License at pinned revision |
|---|---|---|
| Balanced Privacy & Security | [yokoffing, NextDNS-Config, `2088ee90`](https://github.com/yokoffing/NextDNS-Config/blob/2088ee90f3cea934bc81b842acb662f716fd099a/README.md) | [GNU GPL v3.0 at `2088ee90`](https://github.com/yokoffing/NextDNS-Config/blob/2088ee90f3cea934bc81b842acb662f716fd099a/LICENSE) |
| Home Protection and Office Compatibility | [khanh0209q, NextDNS-Config-Set-And-Forget, `239e7019`](https://github.com/khanh0209q/NextDNS-Config-Set-And-Forget/blob/239e7019fc1b5b75314b50b8bfc95d024dca2815/README.md) | [CC BY 4.0 at `239e7019`](https://github.com/khanh0209q/NextDNS-Config-Set-And-Forget/blob/239e7019fc1b5b75314b50b8bfc95d024dca2815/LICENSE) · [Creative Commons license](https://creativecommons.org/licenses/by/4.0/) |

DNS Companion adapts a small selection of API settings into its own manifest format. The original guides and assets are omitted. These entries credit their sources without implying author approval. They represent selected settings from the reference guides. The API, catalog, and retired-field checks still run at preview and apply. This revision changes the provenance metadata of the bundled entries. The operation lists retain their previous values.

The preset picker links to the pinned guide and license. Schema v1 exports retain `author`, `licenseUrl`, and `modifications` alongside the existing `url`, `commit`, and `license` fields. These additions are optional so existing custom and exported v1 manifests still import. Source URLs from imported manifests remain untrusted metadata and are never fetched by the app.

The full-screen preview scrolls to the selected preset's review. The review shows its target account and profile, counts changes, matches, and skipped entries, and shows the previous and proposed value for supported switches. The bundled references and their pinned revisions are shared by the picker, exports, and bulk tools. Applying a preset still requires an explicit action.

Bulk preflight includes the same counts and an expandable review for each target, including prior values for supported switches, skipped reasons, and high-risk notes.

## Manifest (illustrative custom synthetic example; NOT upstream preset)
```json
{
  "schemaVersion": 1,
  "id": "example-custom",
  "revision": "1.0.0",
  "title": "Example",
  "source": {"kind":"custom","url":null,"commit":null,"license":null},
  "variant": "default",
  "operations": [
    {"kind":"set","path":"security.threatIntelligenceFeeds","value":true},
    {"kind":"addCatalog","collection":"privacy.blocklists","id":"nextdns-recommended"}
  ]
}
```
Operations allowlisted: set supported field, add/remove selected catalog/domain, replace selection only explicit, add/delete rewrite only deliberate; schema validates fields, types, limits and conflicts. Unspecified fields remain unchanged, never fill defaults. Membership, profile deletion/rename, log clearing, IP update token and credentials excluded. Logging location/recreation changes promoted to high-risk. Never fetch arbitrary source URL from imported manifest; provenance shown as text.

## Mapping procedure
For scope changes, record the recommendation in your own words, its exact API path or catalog ID, its variant, and why it is applied or skipped. Yokoffing retired fields (Google Safe Browsing, legacy DGA/IDN/typosquatting) are shown as skipped by preview validation. Manual TLD blocking uses the denylist. Keep Khanh Home and Office distinct. Verify IDs against current official catalogs. Skip ambiguous or unavailable values with a reason. Review licenses again before pinning newer revisions or expanding the selected settings.

## Update and apply
Use HTTPS project-owned release manifest with known origin, checksum per version; consider signed manifest and pinned public key design before release. Download via separate no-auth client, validate before display. No automatic code/config execution; show new version, changelog, attribution and user consent. Local stored custom revisions unaffected.
Load current profile and role -> compute semantic diff -> user selects operations, see blocked/skipped fields and adverse effects -> snapshot -> re-fetch to detect conflict -> apply -> verify each result -> report. Rollback only for supported settings after fresh diff; cannot resurrect erased logs, membership state or deleted profiles. Never overwrite concurrent remote edits silently. Imports remain drafts until confirmed.
